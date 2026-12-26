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
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.msls1441.agyclibox.engine.ContainerPaths
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

private val FullscreenExitIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "WebUiFullscreenExitIcon",
        defaultWidth = 20.dp,
        defaultHeight = 20.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(9f, 4f); lineTo(9f, 9f); lineTo(4f, 9f)
            moveTo(20f, 9f); lineTo(15f, 9f); lineTo(15f, 4f)
            moveTo(15f, 20f); lineTo(15f, 15f); lineTo(20f, 15f)
            moveTo(4f, 15f); lineTo(9f, 15f); lineTo(9f, 20f)
        }
    }.build()
}

/**
 * Embedded Antigravity WebUI (`agy --hub`) screen hosted on the leftmost GUI tab.
 *
 * - Top bar (`☰` + session pills + `+`) and left sidebar drawer (`GUI 工作台`) match
 *   `TerminalTabScreen` 1:1 in structure and visual polish.
 * - Automatically starts the default/active container's `agy --hub` WebUI on first entry.
 * - Shows clear loading prompts during both backend startup and initial WebView rendering.
 * - Retains live WebView instances in [webViewPool] across bottom-bar tab switches.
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
    LaunchedEffect(uiState.activeContainerId, containers.size) {
        sessionManager.ensureStartedForActiveContainer()
    }

    val activeContainerId = uiState.activeContainerId
    val activeSession = uiState.activeSession
    val activeContainerName = uiState.activeContainerName
        .ifBlank { containers.firstOrNull { it.id == activeContainerId }?.name ?: "默认容器" }

    // Active/open GUI session tabs shown in both the top strip and the left drawer.
    val openSessions = remember(uiState.sessions, containers) {
        val orderById = containers.withIndex().associate { it.value.id to it.index }
        uiState.sessions.values
            .filter { !(it.phase == WebUiPhase.IDLE && it.userStopped) }
            .sortedBy { orderById[it.containerId] ?: Int.MAX_VALUE }
    }

    val surfaceArgb = MiuixTheme.colorScheme.surface.toArgb()

    val webEntry = remember(activeContainerId, activeSession?.phase) {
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
                onRequestWebPermission = { request, _ ->
                    val originUrl = request.origin?.toString()
                    val wantsAudio = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                    if (!wantsAudio || !WebUiProtocolHelpers.isLocalHubUrl(originUrl, expectedPort = null)) {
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

    LaunchedEffect(webEntry, activeSession?.hubUrl, activeSession?.revision, isDarkTheme) {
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

    // Back press priority: close drawer -> WebView history -> exit fullscreen -> MainActivity backgrounding.
    BackHandler(enabled = showDrawer) {
        showDrawer = false
    }
    BackHandler(enabled = !showDrawer && webEntry?.canGoBack == true) {
        webEntry?.webView?.goBack()
    }
    BackHandler(enabled = !showDrawer && webEntry?.canGoBack != true && isFullscreen) {
        onToggleFullscreen(false)
    }

    val openNewGuiAction: () -> Unit = {
        if (containers.size <= 1) {
            scope.launch { sessionManager.restartActiveContainer() }
        } else {
            showContainerPicker = true
        }
    }

    // Fixed viewport sizing (mirrors TerminalTabScreen): NEVER resize the WebView when the
    // soft keyboard opens or the floating bottom bar hides. Instead, pan upward cleanly only
    // as needed so the focused input stays above the keyboard without triggering CSS zoom/reflow.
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
        // Re-check once after focus settles when tapping directly into the WebView composer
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
            .background(MiuixTheme.colorScheme.background),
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
                    canOpenNew = containers.size > 1 || uiState.isContainerInstalled,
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
                        WebUiStoppedStateCard(
                            containerName = activeContainerName,
                            onStart = {
                                scope.launch { sessionManager.restartActiveContainer() }
                            },
                            onOpenTerminal = {
                                val cid = activeContainerId ?: containers.firstOrNull()?.id
                                if (cid != null) onOpenTerminalWithCommand(cid, null)
                            },
                            modifier = Modifier.align(Alignment.Center),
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
                            hostBackgroundArgb = surfaceArgb,
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, -animatedWebUiPanPx) },
                        )

                        // Overlay linear progress bar so it NEVER resizes the WebView viewport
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

                        // Explicit loading overlay while WebView is fetching/initializing the SPA UI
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

                        // Page-level load failure overlay (after automatic connection retries)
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
                                        if (activeContainerId != null) {
                                            webViewPool.evict(activeContainerId)
                                        }
                                        sessionManager.restartActiveContainer()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Minimal floating exit pill in fullscreen mode
        if (isFullscreen) {
            Surface(
                shape = CircleShape,
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f),
                border = BorderStroke(0.75.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.28f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 10.dp, end = 12.dp)
                    .clip(CircleShape)
                    .clickable { onToggleFullscreen(false) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = FullscreenExitIcon,
                        contentDescription = "退出全屏",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "退出全屏",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // Animated Left GUI Sidebar Drawer (matches TerminalSidebarDrawer 1:1)
        WebUiSidebarDrawer(
            visible = showDrawer,
            activeContainerId = activeContainerId,
            activeContainerName = activeContainerName,
            activeSession = activeSession,
            openSessions = openSessions,
            isContainerInstalled = uiState.isContainerInstalled,
            canOpenNew = containers.size > 1 || uiState.isContainerInstalled,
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
                    if (activeContainerId != null) {
                        webViewPool.evict(activeContainerId)
                    }
                    sessionManager.restartActiveContainer()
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

    if (showDebugLogsDialog) {
        val combinedLogs = buildList {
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
        WindowDialog(
            show = true,
            title = "WebUI 调试日志 · $activeContainerName",
            summary = if (combinedLogs.isEmpty()) "暂无错误或音频调试输出" else "可用于排查麦克风、网络或服务异常",
            onDismissRequest = { showDebugLogsDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (combinedLogs.isNotEmpty()) {
                    WebUiLogBox(logs = combinedLogs)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(
                                ClipData.newPlainText("AgyWebUI Logs", combinedLogs.joinToString("\n")),
                            )
                            Toast.makeText(context, "已复制调试日志", Toast.LENGTH_SHORT).show()
                        },
                        enabled = combinedLogs.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "复制日志", style = MiuixTheme.textStyles.button)
                    }
                    Button(
                        onClick = { showDebugLogsDialog = false },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "关闭", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    if (showContainerPicker) {
        WebUiContainerPickerDialog(
            containers = containers,
            activeContainerId = activeContainerId,
            sessions = uiState.sessions,
            isContainerInstalled = { container ->
                ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
            },
            onSelectInstalled = { selected ->
                showContainerPicker = false
                scope.launch {
                    sessionManager.selectAndStartContainer(selected.id)
                }
            },
            onSelectUninstalled = {
                showContainerPicker = false
                onNavigateToContainers()
            },
            onDismiss = { showContainerPicker = false },
        )
    }
}

@Composable
private fun WebUiWebViewHost(
    entry: WebUiWebViewPool.Entry,
    hostBackgroundArgb: Int,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(entry) {
        onDispose {
            // Detach without destroying so switching tabs preserves live WebUI DOM & WebSocket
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

/**
 * Strips Android IME [AndroidWindowInsets] before dispatching to the child Chromium WebView
 * so `interactive-widget=resizes-content` never resizes or zooms the WebUI layout viewport
 * when the soft keyboard toggles; Compose pans the fixed-size viewport smoothly instead.
 */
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
  // When typing inside the bottom chat composer (lower half of viewport), pan the full
  // viewport bottom flush above the keyboard so the model picker, mic, send, and checkout
  // toolbar rows below the textarea are never cut off by the keyboard.
  if (vh > 0 && r.bottom >= vh * 0.45) {
    return Math.round(vh * dpr);
  }
  return Math.round(r.bottom * dpr);
})()
"""

private fun attachWebView(host: FrameLayout, entry: WebUiWebViewPool.Entry) {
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

/**
 * Top bar matching `TerminalSessionTabStrip` 1:1 (`☰` | session pills | `+`).
 */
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
    val accent = AgySemanticColors.accentColor()
    val running = AgySemanticColors.runningColor()
    val error = AgySemanticColors.errorColor()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WebUiHeaderActionButton(
                label = "☰",
                enabled = true,
                onClick = onOpenDrawer,
            )

            if (openSessions.isEmpty()) {
                if (activeContainerName.isNotEmpty()) {
                    StatusPill(
                        text = activeContainerName,
                        color = accent,
                        modifier = Modifier.widthIn(max = 180.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
            } else {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(openSessions, key = { it.containerId }) { session ->
                        val selected = session.containerId == activeContainerId
                        val pillBg = if (selected) {
                            accent.copy(alpha = 0.16f)
                        } else {
                            MiuixTheme.colorScheme.surfaceContainer
                        }
                        val borderColor = if (selected) {
                            accent.copy(alpha = 0.5f)
                        } else {
                            MiuixTheme.colorScheme.outline.copy(alpha = 0.18f)
                        }
                        val dotColor = when (session.phase) {
                            WebUiPhase.RUNNING -> running
                            WebUiPhase.STARTING, WebUiPhase.IDLE -> accent
                            WebUiPhase.ERROR -> error
                        }
                        val chipLabel = session.containerName.ifBlank { "GUI" }

                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                            border = BorderStroke(0.75.dp, borderColor),
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable { onSelectSession(session.containerId) }
                                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                                Text(
                                    text = chipLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) accent else MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 148.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable { onCloseSession(session.containerId) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "×",
                                        fontSize = 14.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            WebUiHeaderActionButton(
                label = "+",
                enabled = canOpenNew,
                onClick = onAddOrSwitch,
            )
        }
    }
}

/**
 * Left sidebar drawer matching `TerminalSidebarDrawer` 1:1 (`GUI 工作台`).
 */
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
    val accent = AgySemanticColors.accentColor()
    val running = AgySemanticColors.runningColor()
    val error = AgySemanticColors.errorColor()
    val isRunning = activeSession?.phase == WebUiPhase.RUNNING
    val isActiveProcess = activeSession?.phase == WebUiPhase.RUNNING || activeSession?.phase == WebUiPhase.STARTING

    Box(modifier = Modifier.fillMaxSize()) {
        androidx.compose.animation.AnimatedVisibility(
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
                    ),
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
        ) {
            Surface(
                modifier = Modifier
                    .width(284.dp)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp),
                color = MiuixTheme.colorScheme.surface,
                shadowElevation = 12.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GUI 工作台",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (activeContainerName.isNotEmpty()) {
                                Text(
                                    text = activeContainerName,
                                    fontSize = 12.sp,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        WebUiHeaderActionButton(
                            label = "×",
                            enabled = true,
                            onClick = onDismiss,
                        )
                    }

                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "GUI 会话 (${openSessions.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                if (canOpenNew) {
                                    Text(
                                        text = "+ 打开容器",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(onClick = onOpenNew)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        if (openSessions.isEmpty()) {
                            item {
                                Text(
                                    text = "暂无活动 WebUI 会话",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        } else {
                            items(openSessions, key = { it.containerId }) { sess ->
                                val selected = sess.containerId == activeContainerId
                                val dotColor = when (sess.phase) {
                                    WebUiPhase.RUNNING -> running
                                    WebUiPhase.STARTING, WebUiPhase.IDLE -> accent
                                    WebUiPhase.ERROR -> error
                                }
                                val subtitle = when (sess.phase) {
                                    WebUiPhase.RUNNING -> sess.port?.let { "运行中 · :$it" } ?: "运行中"
                                    WebUiPhase.STARTING, WebUiPhase.IDLE -> "正在启动..."
                                    WebUiPhase.ERROR -> "启动异常"
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) {
                                        accent.copy(alpha = 0.14f)
                                    } else {
                                        MiuixTheme.colorScheme.surfaceContainer
                                    },
                                    border = if (selected) {
                                        BorderStroke(0.75.dp, accent.copy(alpha = 0.45f))
                                    } else {
                                        null
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectSession(sess.containerId) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sess.containerName.ifBlank { "GUI" },
                                                fontSize = 13.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) accent else MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = subtitle,
                                                fontSize = 11.sp,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .clickable { onCloseSession(sess.containerId) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "×",
                                                fontSize = 14.sp,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(2.dp))
                            HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "快捷操作",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        item {
                            WebUiDrawerActionRow(
                                title = "刷新当前页面",
                                subtitle = "重新加载 WebUI 界面",
                                enabled = isRunning,
                                onClick = onRefreshPage,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "全屏模式",
                                subtitle = "隐藏系统栏与顶部标签",
                                enabled = isRunning,
                                onClick = onEnterFullscreen,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "重启 WebUI 服务",
                                subtitle = "重新启动 agy --hub 并重新连接",
                                enabled = isContainerInstalled,
                                onClick = onRestartServer,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "在外部浏览器打开",
                                subtitle = activeSession?.hubUrl ?: "需 WebUI 服务运行后可用",
                                enabled = isRunning && !activeSession?.hubUrl.isNullOrBlank(),
                                onClick = onOpenInBrowser,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "停止当前 WebUI",
                                subtitle = "关闭当前容器的 WebUI 后台进程",
                                enabled = isActiveProcess,
                                onClick = onStopServer,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "切换到当前容器终端",
                                subtitle = "在终端页执行命令或查看环境",
                                enabled = activeContainerId != null,
                                onClick = onOpenTerminal,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = if (hasMicPermission) "麦克风权限（已授权）" else "授予麦克风权限",
                                subtitle = if (hasMicPermission) "WebUI 语音输入已就绪" else "点击授予录音权限以启用 WebUI 麦克风",
                                enabled = true,
                                onClick = onRequestMicPermission,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "查看 WebUI 调试日志",
                                subtitle = "查看服务输出与 WebView 麦克风/控制台日志",
                                enabled = true,
                                onClick = onOpenDebugLogs,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "当前容器设置",
                                subtitle = "启动参数、自动启动 Agent 与多 Agent 配置",
                                enabled = activeContainerId != null,
                                onClick = onOpenContainerSettings,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "Agent 配置文件编辑器",
                                subtitle = "可视化编辑 Agy / Codex / Claude 配置文件",
                                enabled = isContainerInstalled && activeContainerId != null,
                                onClick = onOpenAgentConfig,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "打开容器文件",
                                subtitle = "浏览目录、导入或导出文件",
                                enabled = isContainerInstalled && activeContainerId != null,
                                onClick = onOpenFileBrowser,
                            )
                        }
                        item {
                            WebUiDrawerActionRow(
                                title = "容器管理",
                                subtitle = "切换、安装或修复容器",
                                enabled = true,
                                onClick = onNavigateToContainers,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebUiDrawerActionRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (enabled) 1f else 0.45f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) {
                    MiuixTheme.colorScheme.onSurface
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(
                    alpha = if (enabled) 1f else 0.5f,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WebUiHeaderActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val bg = MiuixTheme.colorScheme.surfaceContainer
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) {
                MiuixTheme.colorScheme.onSurface
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.4f)
            },
        )
    }
}

@Composable
private fun WebUiStoppedStateCard(
    containerName: String,
    onStart: () -> Unit,
    onOpenTerminal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "WebUI 服务已停止",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = "当前容器：$containerName",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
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
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = "启动 GUI", style = MiuixTheme.textStyles.button)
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
            .padding(horizontal = 24.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                color = MiuixTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = "GUI 加载中...",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = statusMessage,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = "当前容器：$containerName · 首次冷启动可能需要 10~30 秒，请稍候",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.85f),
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
                .padding(horizontal = 32.dp),
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    color = MiuixTheme.colorScheme.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = if (progress in 1..99) "GUI 界面加载中 ($progress%)..." else "GUI 界面加载中...",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "正在连接「$containerName」的 Antigravity WebUI",
                    fontSize = 12.sp,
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
                .padding(horizontal = 24.dp),
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "GUI 页面加载失败",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = errorMessage,
                    fontSize = 13.sp,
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
            .padding(horizontal = 24.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(text = containerName, color = AgySemanticColors.errorColor())
                Text(
                    text = session.statusMessage.ifBlank { "GUI 启动失败" },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = session.errorDetail ?: "无法启动 Antigravity WebUI，请重试或前往终端排查。",
                fontSize = 13.sp,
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
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MiuixTheme.colorScheme.background,
        border = BorderStroke(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 160.dp),
    ) {
        Text(
            text = logs.joinToString("\n"),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(10.dp),
        )
    }
}

@Composable
private fun WebUiContainerPickerDialog(
    containers: List<ContainerConfig>,
    activeContainerId: String?,
    sessions: Map<String, WebUiContainerSessionState>,
    isContainerInstalled: (ContainerConfig) -> Boolean,
    onSelectInstalled: (ContainerConfig) -> Unit,
    onSelectUninstalled: () -> Unit,
    onDismiss: () -> Unit,
) {
    val runningColor = AgySemanticColors.runningColor()
    val accentColor = AgySemanticColors.accentColor()
    val warningColor = AgySemanticColors.warningColor()

    WindowDialog(
        show = true,
        title = "打开 GUI · 选择容器",
        summary = "点击已安装容器即可打开或切换 Antigravity WebUI；未安装容器将跳转容器页",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(containers.size, key = { idx -> containers[idx].id }) { index ->
                    val container = containers[index]
                    val installed = isContainerInstalled(container)
                    val sess = sessions[container.id]
                    val isCurrent = container.id == activeContainerId
                    val (pillText, pillColor) = when {
                        !installed -> "未安装" to warningColor
                        sess?.phase == WebUiPhase.RUNNING -> "运行中" to runningColor
                        sess?.phase == WebUiPhase.STARTING -> "启动中" to accentColor
                        isCurrent -> "当前" to MiuixTheme.colorScheme.primary
                        else -> "已安装" to runningColor
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            if (isCurrent) 1.2.dp else 0.75.dp,
                            if (isCurrent) MiuixTheme.colorScheme.primary.copy(alpha = 0.6f)
                            else MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (installed) onSelectInstalled(container)
                                    else onSelectUninstalled()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "${index + 1}. ${container.name}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = container.installProfile.displayName,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            StatusPill(text = pillText, color = pillColor)
                        }
                    }
                }
            }
            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
