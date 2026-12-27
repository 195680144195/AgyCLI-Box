package com.msls1441.agyclibox.webui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Insets
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.view.WindowInsets as AndroidWindowInsets
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.msls1441.agyclibox.engine.ContainerPaths
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.ContainerLauncherMode
import com.msls1441.agyclibox.ui.components.EmptySessionContainerLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.FullScreen
import top.yukonga.miuix.kmp.icon.symbol.Menu
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Embedded Antigravity WebUI (`agy --hub`) screen hosted on the leftmost GUI tab,
 * using HyperOS 4 Miuix top bar, sidebar drawer, cards, indicators, and dialogs.
 */
@Composable
fun WebUiTabScreen(
    sessionManager: WebUiSessionManager,
    webViewPool: WebUiWebViewPool,
    containers: List<ContainerConfig>,
    isDarkTheme: Boolean,
    bottomOverlayPadding: Dp,
    isFullscreen: Boolean,
    onToggleFullscreen: (Boolean) -> Unit,
    onNavigateToContainers: () -> Unit,
    onOpenTerminalWithCommand: (containerId: String, command: String?) -> Unit,
    onOpenFileBrowser: (String) -> Unit,
    onOpenContainerSettings: (String) -> Unit,
    onOpenAgentConfig: (String) -> Unit,
    onDrawerVisibilityChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val uiState by sessionManager.uiState.collectAsStateWithLifecycle()

    var showDrawer by remember { mutableStateOf(false) }
    var showContainerPicker by remember { mutableStateOf(false) }
    var showDebugLogsDialog by remember { mutableStateOf(false) }
    var showLogsExpanded by remember { mutableStateOf(false) }
    var webViewportHeightPx by remember { mutableIntStateOf(0) }
    var focusedInputBottomPx by remember { mutableStateOf<Int?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingMicPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback == null) return@rememberLauncherForActivityResult
        callback.onReceiveValue(extractFileChooserUris(result.resultCode, result.data))
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        val req = pendingMicPermissionRequest
        pendingMicPermissionRequest = null
        if (req != null) {
            if (granted) {
                runCatching { req.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) }
            } else {
                runCatching { req.deny() }
                Toast.makeText(context, "未授予麦克风权限，无法使用 WebUI 语音功能", Toast.LENGTH_SHORT).show()
            }
        } else {
            val msg = if (granted) "已授予麦克风权限，WebUI 语音输入可用" else "未授予麦克风权限"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(showDrawer) {
        if (showDrawer) {
            hasMicPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        }
        onDrawerVisibilityChanged(showDrawer)
    }

    DisposableEffect(Unit) {
        onDispose {
            onDrawerVisibilityChanged(false)
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            pendingMicPermissionRequest?.let { runCatching { it.deny() } }
            pendingMicPermissionRequest = null
        }
    }

    // Automatically open the active/default container's GUI when entering this tab.
    // Startup work is detached onto sessionManager.scope so recomposition never cancels it.
    LaunchedEffect(uiState.activeContainerId, containers.size) {
        sessionManager.ensureStartedForActiveContainer()
    }

    val activeContainerId = uiState.activeContainerId
    val activeSession = uiState.activeSession
    val activeContainerName = uiState.activeContainerName
        .ifBlank { containers.firstOrNull { it.id == activeContainerId }?.name ?: "默认容器" }

    val openSessions = remember(uiState.sessions, containers) {
        val orderById = containers.withIndex().associate { it.value.id to it.index }
        uiState.sessions.values
            .filter { !(it.phase == WebUiPhase.IDLE && it.userStopped) }
            .sortedBy { orderById[it.containerId] ?: Int.MAX_VALUE }
    }

    val surfaceArgb = MiuixTheme.colorScheme.surface.toArgb()

    val webEntry = remember(activeContainerId, activeSession?.phase, activeSession?.revision) {
        if (activeContainerId != null && activeSession?.phase == WebUiPhase.RUNNING) {
            webViewPool.getOrCreate(
                context = context,
                containerId = activeContainerId,
                backgroundColorArgb = surfaceArgb,
                onOpenExternalUrl = { url -> sessionManager.openUrlInExternalBrowser(url) },
                onRequestFileChooser = { intent, callback ->
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = callback
                    runCatching {
                        fileChooserLauncher.launch(intent)
                    }.onFailure {
                        pendingFileCallback = null
                        callback.onReceiveValue(null)
                    }
                },
                onRequestWebPermission = { request, expectedPort ->
                    val originUrl = request.origin?.toString()
                    val wantsAudio = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                    val allowedOrigin = expectedPort != null &&
                        expectedPort > 0 &&
                        WebUiProtocolHelpers.isLocalHubUrl(originUrl, expectedPort)
                    if (!wantsAudio || !allowedOrigin) {
                        runCatching { request.deny() }
                    } else {
                        val grantedNow = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        hasMicPermission = grantedNow
                        if (grantedNow) {
                            runCatching { request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) }
                        } else {
                            pendingMicPermissionRequest?.let { stale ->
                                if (stale !== request) runCatching { stale.deny() }
                            }
                            pendingMicPermissionRequest = request
                            runCatching {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }.onFailure {
                                pendingMicPermissionRequest = null
                                runCatching { request.deny() }
                            }
                        }
                    }
                },
                onCancelWebPermission = { canceled ->
                    if (pendingMicPermissionRequest === canceled) {
                        pendingMicPermissionRequest = null
                    }
                },
            )
        } else {
            null
        }
    }

    LaunchedEffect(webEntry, surfaceArgb) {
        if (webEntry != null) {
            webViewPool.updateBackgroundColor(webEntry, surfaceArgb)
        }
    }

    LaunchedEffect(webEntry, activeSession?.hubUrl, activeSession?.revision) {
        if (webEntry != null && activeSession?.phase == WebUiPhase.RUNNING && !activeSession.hubUrl.isNullOrBlank()) {
            webViewPool.loadIfNeeded(
                entry = webEntry,
                rawHubUrl = activeSession.hubUrl,
                port = activeSession.port,
                revision = activeSession.revision,
                isDark = isDarkTheme,
            )
        }
    }

    BackHandler(enabled = showDrawer) {
        showDrawer = false
    }
    BackHandler(enabled = !showDrawer && webEntry?.canGoBack == true) {
        webEntry?.webView?.goBack()
    }
    BackHandler(enabled = !showDrawer && webEntry?.canGoBack != true && isFullscreen) {
        onToggleFullscreen(false)
    }

    val canOpenNewGui = containers.size > 1 ||
        (uiState.isContainerInstalled &&
            activeSession?.phase != WebUiPhase.RUNNING &&
            activeSession?.phase != WebUiPhase.STARTING)

    val openNewGuiAction: () -> Unit = {
        if (containers.size <= 1) {
            scope.launch { sessionManager.ensureStartedForActiveContainer() }
        } else {
            showContainerPicker = true
        }
    }

    val stableBottomPadding = if (isFullscreen) 0.dp else bottomOverlayPadding
    val stableBottomPaddingPx = with(density) { stableBottomPadding.roundToPx() }
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val occludedBottomPx = (imeBottomPx - stableBottomPaddingPx).coerceAtLeast(0)
    val comfortMarginPx = with(density) { 18.dp.roundToPx() }

    LaunchedEffect(webEntry, occludedBottomPx > 0) {
        if (occludedBottomPx <= 0) {
            focusedInputBottomPx = null
            return@LaunchedEffect
        }
        val wv = webEntry?.webView ?: return@LaunchedEffect
        fun queryActiveInputBottom() {
            wv.evaluateJavascript(ACTIVE_INPUT_BOTTOM_JS) { raw ->
                val parsed = raw?.trim()?.trim('"')?.toIntOrNull()
                focusedInputBottomPx = parsed?.takeIf { it >= 0 }
            }
        }
        queryActiveInputBottom()
        delay(140L)
        queryActiveInputBottom()
    }

    val targetWebUiPanPx = WebUiProtocolHelpers.computeWebUiImePanPx(
        focusedBottomPx = focusedInputBottomPx,
        viewportHeightPx = webViewportHeightPx,
        occludedBottomPx = occludedBottomPx,
        comfortMarginPx = comfortMarginPx,
    )
    val animatedWebUiPanPx by animateIntAsState(
        targetValue = targetWebUiPanPx,
        animationSpec = tween(durationMillis = 120),
        label = "webUiFixedViewportImePan",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = stableBottomPadding),
        ) {
            if (!isFullscreen) {
                WebUiSessionTabStrip(
                    activeContainerId = activeContainerId,
                    activeContainerName = activeContainerName,
                    openSessions = openSessions,
                    canOpenNew = canOpenNewGui,
                    onOpenDrawer = { showDrawer = true },
                    onSelectSession = { containerId ->
                        scope.launch { sessionManager.switchToContainerTab(containerId) }
                    },
                    onCloseSession = { containerId ->
                        scope.launch {
                            sessionManager.stopContainerWebUi(containerId)
                            webViewPool.evict(containerId)
                        }
                    },
                    onAddOrSwitch = openNewGuiAction,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .background(MiuixTheme.colorScheme.surface)
                    .onSizeChanged { size ->
                        webViewportHeightPx = size.height
                    },
            ) {
                when {
                    activeSession != null &&
                        activeSession.phase == WebUiPhase.IDLE &&
                        activeSession.userStopped -> {
                        EmptySessionContainerLauncher(
                            mode = ContainerLauncherMode.GUI,
                            containers = containers,
                            activeContainerId = activeContainerId,
                            isContainerInstalled = { container ->
                                ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
                            },
                            onSelectInstalled = { selected ->
                                scope.launch {
                                    sessionManager.selectAndStartContainer(selected.id)
                                }
                            },
                            onSelectUninstalled = {
                                onNavigateToContainers()
                            },
                            onNavigateToContainers = onNavigateToContainers,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    activeSession == null ||
                        activeSession.phase == WebUiPhase.IDLE ||
                        activeSession.phase == WebUiPhase.STARTING -> {
                        WebUiLoadingStateCard(
                            containerName = activeContainerName,
                            statusMessage = activeSession?.statusMessage
                                ?.ifBlank { "正在启动 Antigravity WebUI 服务..." }
                                ?: "正在准备默认容器 GUI...",
                            logs = activeSession?.recentLogs.orEmpty(),
                            showLogsExpanded = showLogsExpanded,
                            onToggleLogs = { showLogsExpanded = !showLogsExpanded },
                            onOpenTerminal = {
                                val cid = activeContainerId ?: containers.firstOrNull()?.id
                                if (cid != null) onOpenTerminalWithCommand(cid, null)
                            },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    activeSession.phase == WebUiPhase.ERROR -> {
                        WebUiErrorStateCard(
                            containerName = activeContainerName,
                            session = activeSession,
                            showLogsExpanded = showLogsExpanded,
                            onToggleLogs = { showLogsExpanded = !showLogsExpanded },
                            onRetry = {
                                scope.launch { sessionManager.restartActiveContainer() }
                            },
                            onNavigateToContainers = onNavigateToContainers,
                            onUpdateAgyInTerminal = {
                                val cid = activeContainerId ?: containers.firstOrNull()?.id
                                if (cid != null) {
                                    onOpenTerminalWithCommand(cid, "agy update\n")
                                }
                            },
                            onOpenTerminal = {
                                val cid = activeContainerId ?: containers.firstOrNull()?.id
                                if (cid != null) {
                                    onOpenTerminalWithCommand(cid, null)
                                }
                            },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    activeSession.phase == WebUiPhase.RUNNING && webEntry != null -> {
                        WebUiWebViewHost(
                            entry = webEntry,
                            webViewPool = webViewPool,
                            hostBackgroundArgb = surfaceArgb,
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, -animatedWebUiPanPx) },
                        )

                        if (webEntry.isPageLoading) {
                            val progress = webEntry.pageProgress
                            if (progress in 1..99) {
                                LinearProgressIndicator(
                                    progress = { progress / 100f },
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth(),
                                )
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = webEntry.isPageLoading && !webEntry.hasRenderedFirstPage,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            WebUiPageLoadingOverlay(
                                containerName = activeContainerName,
                                progress = webEntry.pageProgress,
                            )
                        }

                        val pageError = webEntry.pageErrorMessage
                        if (!pageError.isNullOrBlank()) {
                            WebUiPageErrorOverlay(
                                errorMessage = pageError,
                                onReload = {
                                    if (activeContainerId != null) {
                                        webViewPool.reload(activeContainerId, isDark = isDarkTheme)
                                    }
                                },
                                onRestartServer = {
                                    scope.launch {
                                        sessionManager.restartActiveContainer()
                                        if (activeContainerId != null) {
                                            webViewPool.evict(activeContainerId)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Native HyperOS 4 GlassIconButton to exit fullscreen
        if (isFullscreen) {
            GlassIconButton(
                onClick = { onToggleFullscreen(false) },
                backdrop = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 10.dp, end = 12.dp),
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.FullScreen),
                    contentDescription = "退出全屏",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Animated HyperOS 4 Left GUI Sidebar Drawer
        WebUiSidebarDrawer(
            visible = showDrawer,
            activeContainerId = activeContainerId,
            activeContainerName = activeContainerName,
            activeSession = activeSession,
            openSessions = openSessions,
            isContainerInstalled = uiState.isContainerInstalled,
            canOpenNew = canOpenNewGui,
            hasMicPermission = hasMicPermission,
            onRequestMicPermission = {
                showDrawer = false
                if (hasMicPermission) {
                    Toast.makeText(context, "麦克风权限已授权，可直接在 WebUI 使用语音", Toast.LENGTH_SHORT).show()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onOpenDebugLogs = {
                showDrawer = false
                showDebugLogsDialog = true
            },
            onDismiss = { showDrawer = false },
            onOpenNew = {
                showDrawer = false
                openNewGuiAction()
            },
            onSelectSession = { containerId ->
                showDrawer = false
                scope.launch { sessionManager.switchToContainerTab(containerId) }
            },
            onCloseSession = { containerId ->
                scope.launch {
                    sessionManager.stopContainerWebUi(containerId)
                    webViewPool.evict(containerId)
                }
            },
            onRefreshPage = {
                showDrawer = false
                if (activeContainerId != null && activeSession?.phase == WebUiPhase.RUNNING) {
                    webViewPool.reload(activeContainerId, isDark = isDarkTheme)
                }
            },
            onEnterFullscreen = {
                showDrawer = false
                onToggleFullscreen(true)
            },
            onRestartServer = {
                showDrawer = false
                scope.launch {
                    sessionManager.restartActiveContainer()
                    if (activeContainerId != null) {
                        webViewPool.evict(activeContainerId)
                    }
                }
            },
            onOpenInBrowser = {
                showDrawer = false
                activeSession?.hubUrl?.let { sessionManager.openUrlInExternalBrowser(it) }
            },
            onStopServer = {
                showDrawer = false
                if (activeContainerId != null) {
                    scope.launch {
                        sessionManager.stopContainerWebUi(activeContainerId)
                        webViewPool.evict(activeContainerId)
                    }
                }
            },
            onOpenTerminal = {
                showDrawer = false
                val cid = activeContainerId ?: containers.firstOrNull()?.id
                if (cid != null) {
                    onOpenTerminalWithCommand(cid, null)
                }
            },
            onOpenContainerSettings = {
                showDrawer = false
                val cid = activeContainerId ?: containers.firstOrNull()?.id
                if (cid != null) {
                    onOpenContainerSettings(cid)
                }
            },
            onOpenAgentConfig = {
                showDrawer = false
                val cid = activeContainerId ?: containers.firstOrNull()?.id
                if (cid != null) {
                    onOpenAgentConfig(cid)
                }
            },
            onOpenFileBrowser = {
                showDrawer = false
                val cid = activeContainerId ?: containers.firstOrNull()?.id
                if (cid != null) {
                    onOpenFileBrowser(cid)
                }
            },
            onNavigateToContainers = {
                showDrawer = false
                onNavigateToContainers()
            },
        )
    }

    // Debug Logs GlassDialog (always composed)
    val combinedLogs = remember(activeSession?.recentLogs, webEntry?.consoleLogs, showDebugLogsDialog) {
        buildList {
            val serverLogs = activeSession?.recentLogs.orEmpty()
            if (serverLogs.isNotEmpty()) {
                add("--- agy --hub 服务日志 ---")
                addAll(serverLogs)
            }
            val jsLogs = webEntry?.consoleLogs.orEmpty()
            if (jsLogs.isNotEmpty()) {
                add("--- WebView 控制台 / 音频日志 ---")
                addAll(jsLogs)
            }
        }
    }
    GlassDialog(
        show = showDebugLogsDialog,
        backdrop = null,
        title = "WebUI 调试日志 · $activeContainerName",
        summary = if (combinedLogs.isEmpty()) "暂无错误或音频调试输出" else "可用于排查麦克风、网络或服务异常",
        onDismissRequest = { showDebugLogsDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (combinedLogs.isNotEmpty()) {
                WebUiLogBox(logs = combinedLogs)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(
                            ClipData.newPlainText("AgyWebUI Logs", combinedLogs.joinToString("\n")),
                        )
                        Toast.makeText(context, "已复制调试日志", Toast.LENGTH_SHORT).show()
                    },
                    enabled = combinedLogs.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = "复制日志", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = { showDebugLogsDialog = false },
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = "关闭", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // Multi-Container GUI Picker GlassDialog (always composed)
    var pickerInstalledMap by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(showContainerPicker, containers) {
        if (showContainerPicker) {
            pickerInstalledMap = withContext(Dispatchers.IO) {
                containers.associate { c ->
                    c.id to ContainerPaths.isRootfsPopulated(context.filesDir, c.id)
                }
            }
        }
    }
    GlassDialog(
        show = showContainerPicker,
        backdrop = null,
        title = "打开 GUI · 选择容器",
        summary = "点击已安装容器即可打开或切换 Antigravity WebUI；未安装容器将跳转容器页",
        onDismissRequest = { showContainerPicker = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    containers.forEachIndexed { index, container ->
                        val installed = pickerInstalledMap[container.id] ?: container.rootfsInstalled
                        val sess = uiState.sessions[container.id]
                        val isCurrent = container.id == activeContainerId
                        val (stateText, stateColor) = when {
                            !installed -> "未安装" to MiuixTheme.colorScheme.error
                            sess?.phase == WebUiPhase.RUNNING -> "运行中" to MiuixTheme.colorScheme.primary
                            sess?.phase == WebUiPhase.STARTING -> "启动中" to MiuixTheme.colorScheme.primary
                            isCurrent -> "当前" to MiuixTheme.colorScheme.primary
                            else -> "已安装" to MiuixTheme.colorScheme.onSurfaceVariantActions
                        }
                        ArrowPreference(
                            title = "${index + 1}. ${container.name}",
                            summary = container.installProfile.displayName,
                            endActions = {
                                Text(
                                    text = stateText,
                                    style = MiuixTheme.textStyles.body2,
                                    color = stateColor,
                                )
                            },
                            onClick = {
                                showContainerPicker = false
                                if (installed) {
                                    scope.launch {
                                        sessionManager.selectAndStartContainer(container.id)
                                    }
                                } else {
                                    onNavigateToContainers()
                                }
                            },
                        )
                    }
                }
            }
            GlassDialogButton(
                onClick = { showContainerPicker = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("取消", style = MiuixTheme.textStyles.button)
            }
        }
    }
}

@Composable
private fun WebUiWebViewHost(
    entry: WebUiWebViewPool.Entry,
    webViewPool: WebUiWebViewPool,
    hostBackgroundArgb: Int,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(entry) {
        onDispose {
            // Clear ActivityResultLauncher / UI callbacks so detached pooled WebViews never pin or invoke stale launchers.
            webViewPool.clearCallbacks(entry)
            (entry.webView.parent as? ViewGroup)?.removeView(entry.webView)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            ImeBlockingFrameLayout(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(hostBackgroundArgb)
                attachWebView(this, entry)
            }
        },
        update = { host ->
            host.setBackgroundColor(hostBackgroundArgb)
            attachWebView(host, entry)
        },
    )
}

private class ImeBlockingFrameLayout(context: Context) : FrameLayout(context) {
    override fun dispatchApplyWindowInsets(insets: AndroidWindowInsets): AndroidWindowInsets {
        val stripped = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            AndroidWindowInsets.Builder(insets)
                .setInsets(AndroidWindowInsets.Type.ime(), Insets.NONE)
                .setVisible(AndroidWindowInsets.Type.ime(), false)
                .build()
        } else {
            insets
        }
        return super.dispatchApplyWindowInsets(stripped)
    }
}

private const val ACTIVE_INPUT_BOTTOM_JS: String = """
(() => {
  const el = document.activeElement;
  if (!el || el === document.body || el === document.documentElement) return -1;
  const dpr = window.devicePixelRatio || 1;
  const r = el.getBoundingClientRect();
  if (!r || (r.width === 0 && r.height === 0)) return -1;
  const vh = window.innerHeight || document.documentElement.clientHeight || 0;
  if (vh > 0 && r.bottom >= vh * 0.45) {
    return Math.round(vh * dpr);
  }
  return Math.round(r.bottom * dpr);
})()
"""

private fun attachWebView(host: FrameLayout, entry: WebUiWebViewPool.Entry) {
    if (entry.isDestroyed) return
    val wv = entry.webView
    if (wv.parent === host) return
    (wv.parent as? ViewGroup)?.removeView(wv)
    host.removeAllViews()
    host.addView(
        wv,
        FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ),
    )
}

@Composable
private fun WebUiSessionTabStrip(
    activeContainerId: String?,
    activeContainerName: String,
    openSessions: List<WebUiContainerSessionState>,
    canOpenNew: Boolean,
    onOpenDrawer: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onAddOrSwitch: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassIconButton(
                onClick = onOpenDrawer,
                size = 36.dp,
                backdrop = null,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Menu),
                    contentDescription = "GUI 工作台",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (openSessions.isEmpty()) {
                Text(
                    text = activeContainerName.ifBlank { "GUI" },
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                val tabColors = GlassTabRowDefaults.neutralColors()
                val tabListState = rememberLazyListState()
                val selectedIdx = openSessions.indexOfFirst { it.containerId == activeContainerId }
                LaunchedEffect(selectedIdx, openSessions.size) {
                    if (selectedIdx in openSessions.indices) {
                        tabListState.animateScrollToItem(selectedIdx)
                    }
                }
                LazyRow(
                    state = tabListState,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(
                        items = openSessions,
                        key = { it.containerId },
                    ) { sess ->
                        val selected = sess.containerId == activeContainerId
                        val bgColor = if (selected) tabColors.selectedContainerColor else tabColors.restingContainerColor
                        val fgColor = if (selected) tabColors.selectedContentColor else tabColors.contentColor
                        Surface(
                            onClick = { onSelectSession(sess.containerId) },
                            shape = CircleShape,
                            color = bgColor,
                            contentColor = fgColor,
                            modifier = Modifier.height(GlassTabRowDefaults.NeutralHeight),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = sess.containerName.ifBlank { "GUI" },
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    color = fgColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 156.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = { onCloseSession(sess.containerId) }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                        contentDescription = "关闭 ${sess.containerName.ifBlank { "GUI" }}",
                                        tint = fgColor.copy(alpha = if (selected) 0.85f else 0.72f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (canOpenNew) {
                GlassIconButton(
                    onClick = onAddOrSwitch,
                    size = 36.dp,
                    backdrop = null,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = "打开或切换 GUI 容器",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WebUiSidebarDrawer(
    visible: Boolean,
    activeContainerId: String?,
    activeContainerName: String,
    activeSession: WebUiContainerSessionState?,
    openSessions: List<WebUiContainerSessionState>,
    isContainerInstalled: Boolean,
    canOpenNew: Boolean,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onOpenDebugLogs: () -> Unit,
    onDismiss: () -> Unit,
    onOpenNew: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onRefreshPage: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onRestartServer: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onStopServer: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenContainerSettings: () -> Unit,
    onOpenAgentConfig: () -> Unit,
    onOpenFileBrowser: () -> Unit,
    onNavigateToContainers: () -> Unit,
) {
    val isRunning = activeSession?.phase == WebUiPhase.RUNNING
    val isActiveProcess = activeSession?.phase == WebUiPhase.RUNNING || activeSession?.phase == WebUiPhase.STARTING

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ -> change.consume() }
                    },
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
        ) {
            Surface(
                modifier = Modifier
                    .width(296.dp)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                color = MiuixTheme.colorScheme.surface,
                shadowElevation = 12.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GUI 工作台",
                                style = MiuixTheme.textStyles.title3,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (activeContainerName.isNotEmpty()) {
                                Text(
                                    text = activeContainerName,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        GlassIconButton(
                            onClick = onDismiss,
                            size = 36.dp,
                            backdrop = null,
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                contentDescription = "关闭侧边栏",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                    ) {
                        item(key = "gui_sessions_title") {
                            SmallTitle(
                                text = "GUI 会话 (${openSessions.size})",
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }

                        item(key = "gui_sessions_card") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                if (openSessions.isEmpty()) {
                                    BasicComponent(
                                        title = "暂无活动 WebUI 会话",
                                        summary = "点击下方打开或切换容器 GUI",
                                    )
                                } else {
                                    openSessions.forEach { sess ->
                                        val selected = sess.containerId == activeContainerId
                                        val subtitle = when (sess.phase) {
                                            WebUiPhase.RUNNING -> sess.port?.let { "运行中 · :$it" } ?: "运行中"
                                            WebUiPhase.STARTING, WebUiPhase.IDLE -> "正在启动..."
                                            WebUiPhase.ERROR -> "启动异常"
                                        }
                                        BasicComponent(
                                            title = if (selected) "${sess.containerName.ifBlank { "GUI" }} · 当前" else sess.containerName.ifBlank { "GUI" },
                                            summary = subtitle,
                                            endActions = {
                                                IconButton(onClick = { onCloseSession(sess.containerId) }) {
                                                    Icon(
                                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                                        contentDescription = "关闭会话",
                                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            },
                                            onClick = { onSelectSession(sess.containerId) },
                                        )
                                    }
                                }
                                if (canOpenNew) {
                                    ArrowPreference(
                                        title = "打开容器 GUI",
                                        startAction = {
                                            Icon(
                                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.primary,
                                                modifier = Modifier.padding(end = 10.dp).size(20.dp),
                                            )
                                        },
                                        onClick = onOpenNew,
                                    )
                                }
                            }
                        }

                        item(key = "gui_actions_title") {
                            SmallTitle(
                                text = "快捷操作",
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }

                        item(key = "gui_actions_card") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                ArrowPreference(
                                    title = "刷新当前页面",
                                    summary = "重新加载 WebUI 界面",
                                    enabled = isRunning,
                                    onClick = onRefreshPage,
                                )
                                ArrowPreference(
                                    title = "全屏模式",
                                    summary = "隐藏系统栏与顶部标签",
                                    enabled = isRunning,
                                    onClick = onEnterFullscreen,
                                )
                                ArrowPreference(
                                    title = "重启 WebUI 服务",
                                    summary = "重新启动 agy --hub 并重新连接",
                                    enabled = isContainerInstalled,
                                    onClick = onRestartServer,
                                )
                                ArrowPreference(
                                    title = "在外部浏览器打开",
                                    summary = activeSession?.hubUrl ?: "需 WebUI 服务运行后可用",
                                    enabled = isRunning && !activeSession?.hubUrl.isNullOrBlank(),
                                    onClick = onOpenInBrowser,
                                )
                                ArrowPreference(
                                    title = "停止当前 WebUI",
                                    summary = "关闭当前容器的 WebUI 后台进程",
                                    enabled = isActiveProcess,
                                    onClick = onStopServer,
                                )
                                ArrowPreference(
                                    title = "切换到当前容器终端",
                                    summary = "在终端页执行命令或查看环境",
                                    enabled = activeContainerId != null,
                                    onClick = onOpenTerminal,
                                )
                                ArrowPreference(
                                    title = if (hasMicPermission) "麦克风权限（已授权）" else "授予麦克风权限",
                                    summary = if (hasMicPermission) "WebUI 语音输入已就绪" else "点击授予录音权限以启用 WebUI 麦克风",
                                    onClick = onRequestMicPermission,
                                )
                                ArrowPreference(
                                    title = "查看 WebUI 调试日志",
                                    summary = "查看服务输出与 WebView 麦克风/控制台日志",
                                    onClick = onOpenDebugLogs,
                                )
                                ArrowPreference(
                                    title = "当前容器设置",
                                    summary = "启动参数、自动启动 Agent 与多 Agent 配置",
                                    enabled = activeContainerId != null,
                                    onClick = onOpenContainerSettings,
                                )
                                ArrowPreference(
                                    title = "Agent 配置文件编辑器",
                                    summary = "可视化编辑 Agy / Codex / Claude 配置文件",
                                    enabled = isContainerInstalled && activeContainerId != null,
                                    onClick = onOpenAgentConfig,
                                )
                                ArrowPreference(
                                    title = "打开容器文件",
                                    summary = "浏览目录、导入或导出文件",
                                    enabled = isContainerInstalled && activeContainerId != null,
                                    onClick = onOpenFileBrowser,
                                )
                                ArrowPreference(
                                    title = "容器管理",
                                    summary = "切换、安装或修复容器",
                                    onClick = onNavigateToContainers,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebUiLoadingStateCard(
    containerName: String,
    statusMessage: String,
    logs: List<String>,
    showLogsExpanded: Boolean,
    onToggleLogs: () -> Unit,
    onOpenTerminal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfiniteProgressIndicator(color = MiuixTheme.colorScheme.primary)
            Text(
                text = "GUI 加载中...",
                style = MiuixTheme.textStyles.title4,
                color = MiuixTheme.colorScheme.onSurfaceContainer,
            )
            Text(
                text = statusMessage,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = "当前容器：$containerName · 首次冷启动可能需要 10~30 秒，请稍候",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )

            if (logs.isNotEmpty()) {
                TextButton(
                    text = if (showLogsExpanded) "收起启动日志" else "查看启动日志 (${logs.size})",
                    onClick = onToggleLogs,
                )
                if (showLogsExpanded) {
                    WebUiLogBox(logs = logs)
                }
            }

            TextButton(
                text = "先去终端看看",
                onClick = onOpenTerminal,
            )
        }
    }
}

@Composable
private fun WebUiPageLoadingOverlay(
    containerName: String,
    progress: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.94f)),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InfiniteProgressIndicator(color = MiuixTheme.colorScheme.primary)
                Text(
                    text = if (progress in 1..99) "GUI 界面加载中 ($progress%)..." else "GUI 界面加载中...",
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                )
                Text(
                    text = "正在连接「$containerName」的 Antigravity WebUI",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun WebUiPageErrorOverlay(
    errorMessage: String,
    onReload: () -> Unit,
    onRestartServer: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.96f)),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "GUI 页面加载失败",
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                )
                Text(
                    text = errorMessage,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onRestartServer,
                        colors = ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "重启服务", style = MiuixTheme.textStyles.button)
                    }
                    Button(
                        onClick = onReload,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "重新加载", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }
}

@Composable
private fun WebUiErrorStateCard(
    containerName: String,
    session: WebUiContainerSessionState,
    showLogsExpanded: Boolean,
    onToggleLogs: () -> Unit,
    onRetry: () -> Unit,
    onNavigateToContainers: () -> Unit,
    onUpdateAgyInTerminal: () -> Unit,
    onOpenTerminal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        insideMargin = PaddingValues(20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "$containerName · ${session.statusMessage.ifBlank { "GUI 启动失败" }}",
                style = MiuixTheme.textStyles.headline2,
                color = MiuixTheme.colorScheme.error,
            )
            Text(
                text = session.errorDetail ?: "无法启动 Antigravity WebUI，请重试或前往终端排查。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

            if (session.recentLogs.isNotEmpty()) {
                TextButton(
                    text = if (showLogsExpanded) "收起日志" else "查看输出日志 (${session.recentLogs.size})",
                    onClick = onToggleLogs,
                )
                if (showLogsExpanded) {
                    WebUiLogBox(logs = session.recentLogs)
                }
            }

            when (session.errorKind) {
                WebUiErrorKind.ROOTFS_NOT_INSTALLED,
                WebUiErrorKind.AGY_NOT_INSTALLED,
                -> {
                    Button(
                        onClick = onNavigateToContainers,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "前往容器管理", style = MiuixTheme.textStyles.button)
                    }
                    TextButton(
                        text = "重新检测并启动",
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                WebUiErrorKind.HUB_UNSUPPORTED -> {
                    Button(
                        onClick = onUpdateAgyInTerminal,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "前往终端升级 agy (agy update)", style = MiuixTheme.textStyles.button)
                    }
                    TextButton(
                        text = "重试启动 GUI",
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onOpenTerminal,
                            colors = ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(text = "打开终端", style = MiuixTheme.textStyles.button)
                        }
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(text = "重新启动", style = MiuixTheme.textStyles.button)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebUiLogBox(logs: List<String>) {
    val scrollState = rememberScrollState()
    LaunchedEffect(logs.size) {
        scrollState.scrollTo(scrollState.maxValue)
    }
    Card(
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 170.dp),
        insideMargin = PaddingValues(12.dp),
    ) {
        Text(
            text = logs.joinToString("\n"),
            style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
        )
    }
}

private fun extractFileChooserUris(resultCode: Int, data: Intent?): Array<Uri>? {
    if (resultCode != Activity.RESULT_OK || data == null) return null
    val clipData = data.clipData
    if (clipData != null && clipData.itemCount > 0) {
        return Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
    }
    return WebChromeClient.FileChooserParams.parseResult(resultCode, data)
}
