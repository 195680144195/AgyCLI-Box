package com.msls1441.agyclibox.webui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.msls1441.agyclibox.engine.ContainerPaths
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

private val FullscreenEnterIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "FullscreenEnterIcon",
        defaultWidth = 22.dp,
        defaultHeight = 22.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
            moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
            moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
            moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
        }
    }.build()
}

private val FullscreenExitIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "FullscreenExitIcon",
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
 * - Automatically starts the default/active container's `agy --hub` WebUI on first entry.
 * - Shows clear loading feedback across both backend cold-start and WebView page rendering.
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
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val uiState by sessionManager.uiState.collectAsStateWithLifecycle()

    var showContainerPicker by remember { mutableStateOf(false) }
    var showMoreActionsDialog by remember { mutableStateOf(false) }
    var showLogsExpanded by remember { mutableStateOf(false) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback == null) return@rememberLauncherForActivityResult

        val uris = extractFileChooserUris(result.resultCode, result.data)
        callback.onReceiveValue(uris)
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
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
            )
        } else {
            null
        }
    }

    LaunchedEffect(webEntry, surfaceArgb) {
        webEntry?.webView?.setBackgroundColor(surfaceArgb)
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

    // Back press priority: WebView history -> exit fullscreen -> let MainActivity handle backgrounding.
    BackHandler(enabled = webEntry?.canGoBack == true) {
        webEntry?.webView?.goBack()
    }
    BackHandler(enabled = webEntry?.canGoBack != true && isFullscreen) {
        onToggleFullscreen(false)
    }

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val effectiveBottomPadding = if (isFullscreen || isImeVisible) 0.dp else bottomOverlayPadding

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = effectiveBottomPadding)
                .imePadding(),
        ) {
            if (!isFullscreen) {
                WebUiTopBar(
                    containerName = activeContainerName,
                    hasMultipleContainers = containers.size > 1,
                    session = activeSession,
                    isPageLoading = webEntry?.isPageLoading == true,
                    onOpenContainerPicker = { showContainerPicker = true },
                    onRefresh = {
                        if (activeContainerId != null && activeSession?.phase == WebUiPhase.RUNNING) {
                            webViewPool.reload(activeContainerId, isDark = isDarkTheme)
                        } else {
                            scope.launch { sessionManager.restartActiveContainer() }
                        }
                    },
                    onEnterFullscreen = { onToggleFullscreen(true) },
                    onOpenMoreActions = { showMoreActionsDialog = true },
                )
            }

            // Thin linear progress bar while page assets are downloading/rendering
            if (activeSession?.phase == WebUiPhase.RUNNING && webEntry?.isPageLoading == true) {
                val progress = webEntry.pageProgress
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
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
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Explicit loading overlay while WebView is fetching/initializing the SPA UI
                        AnimatedVisibility(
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

    if (showMoreActionsDialog) {
        WebUiMoreActionsDialog(
            containerName = activeContainerName,
            hubUrl = activeSession?.hubUrl,
            isRunning = activeSession?.phase == WebUiPhase.RUNNING,
            onRefresh = {
                showMoreActionsDialog = false
                if (activeContainerId != null && activeSession?.phase == WebUiPhase.RUNNING) {
                    webViewPool.reload(activeContainerId, isDark = isDarkTheme)
                }
            },
            onRestart = {
                showMoreActionsDialog = false
                scope.launch {
                    if (activeContainerId != null) {
                        webViewPool.evict(activeContainerId)
                    }
                    sessionManager.restartActiveContainer()
                }
            },
            onStop = {
                showMoreActionsDialog = false
                scope.launch {
                    if (activeContainerId != null) {
                        webViewPool.evict(activeContainerId)
                        sessionManager.stopContainerWebUi(activeContainerId)
                    }
                }
            },
            onOpenInBrowser = {
                showMoreActionsDialog = false
                activeSession?.hubUrl?.let { sessionManager.openUrlInExternalBrowser(it) }
            },
            onOpenTerminal = {
                showMoreActionsDialog = false
                val cid = activeContainerId ?: containers.firstOrNull()?.id
                if (cid != null) {
                    onOpenTerminalWithCommand(cid, null)
                }
            },
            onToggleFullscreen = {
                showMoreActionsDialog = false
                onToggleFullscreen(!isFullscreen)
            },
            onDismiss = { showMoreActionsDialog = false },
        )
    }
}

@Composable
private fun WebUiWebViewHost(
    entry: WebUiWebViewPool.Entry,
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
            FrameLayout(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                attachWebView(this, entry)
            }
        },
        update = { host ->
            attachWebView(host, entry)
        },
    )
}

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

@Composable
private fun WebUiTopBar(
    containerName: String,
    hasMultipleContainers: Boolean,
    session: WebUiContainerSessionState?,
    isPageLoading: Boolean,
    onOpenContainerPicker: () -> Unit,
    onRefresh: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onOpenMoreActions: () -> Unit,
) {
    val runningColor = AgySemanticColors.runningColor()
    val accentColor = AgySemanticColors.accentColor()
    val errorColor = AgySemanticColors.errorColor()

    val (dotColor, subtitle) = when {
        session == null || session.phase == WebUiPhase.IDLE ->
            MiuixTheme.colorScheme.onSurfaceVariantSummary to "准备中"
        session.phase == WebUiPhase.STARTING ->
            accentColor to "正在启动服务..."
        session.phase == WebUiPhase.RUNNING && isPageLoading ->
            accentColor to "GUI 加载中..."
        session.phase == WebUiPhase.RUNNING ->
            runningColor to (session.port?.let { "WebUI · :$it" } ?: "WebUI 运行中")
        else ->
            errorColor to "启动异常"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MiuixTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenContainerPicker),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Column(
                            modifier = Modifier.widthIn(max = 200.dp),
                        ) {
                            Text(
                                text = if (hasMultipleContainers) "$containerName ▾" else containerName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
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
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = MiuixIcons.Refresh,
                            contentDescription = "刷新",
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onEnterFullscreen) {
                        Icon(
                            imageVector = FullscreenEnterIcon,
                            contentDescription = "全屏",
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onOpenMoreActions) {
                        Icon(
                            imageVector = MiuixIcons.More,
                            contentDescription = "更多操作",
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MiuixTheme.colorScheme.outline.copy(alpha = 0.16f))
        }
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
        title = "切换 GUI 容器",
        summary = "选择要打开 Antigravity WebUI 的容器",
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

@Composable
private fun WebUiMoreActionsDialog(
    containerName: String,
    hubUrl: String?,
    isRunning: Boolean,
    onRefresh: () -> Unit,
    onRestart: () -> Unit,
    onStop: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onOpenTerminal: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onDismiss: () -> Unit,
) {
    WindowDialog(
        show = true,
        title = "WebUI 操作 · $containerName",
        summary = hubUrl ?: "管理当前容器的 Antigravity WebUI",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isRunning) {
                WebUiActionRow(label = "刷新当前页面", onClick = onRefresh)
                WebUiActionRow(label = "进入全屏沉浸模式", onClick = onToggleFullscreen)
                if (!hubUrl.isNullOrBlank()) {
                    WebUiActionRow(label = "在外部浏览器打开", onClick = onOpenInBrowser)
                }
            }
            WebUiActionRow(label = "重启 WebUI 服务", onClick = onRestart)
            WebUiActionRow(label = "切换到当前容器终端", onClick = onOpenTerminal)
            if (isRunning) {
                WebUiActionRow(
                    label = "停止 WebUI 服务",
                    textColor = AgySemanticColors.errorColor(),
                    onClick = onStop,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            TextButton(
                text = "关闭",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WebUiActionRow(
    label: String,
    onClick: () -> Unit,
    textColor: Color = MiuixTheme.colorScheme.onSurface,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MiuixTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
