package com.msls1441.agyclibox.terminal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.foundation.text.selection.SelectionContainer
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
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Primary Terminal tab screen hosting:
 * 1. Immersive Miuix top bar with `☰` left sidebar drawer button, beautified pill session tabs, and `+`.
 * 2. Animated Left Terminal Drawer (session switcher + quick actions).
 * 3. [AgyTerminalView] inside [AndroidView] occupying remaining `weight(1f)` space with
 *    rock-solid touchscreen vertical scrolling (no parent Compose verticalScroll / HorizontalPager).
 * 4. HyperOS-styled expandable [ExtraKeysBar] with optional Chinese IME composer row.
 */
@Composable
fun TerminalTabScreen(
    sessionManager: TerminalSessionManager,
    bottomOverlayPadding: Dp = 0.dp,
    onNavigateToContainers: () -> Unit = {},
    modifier: Modifier = Modifier,
    containers: List<ContainerConfig> = emptyList(),
    isFullscreen: Boolean = false,
    onToggleFullscreen: (Boolean) -> Unit = {},
    onOpenFileBrowser: (String) -> Unit = {},
    onOpenAgySettings: (String) -> Unit = {},
    onDrawerVisibilityChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val uiState by sessionManager.uiState.collectAsStateWithLifecycle()
    val activeSession by sessionManager.activeSession.collectAsStateWithLifecycle()
    val appearance by sessionManager.appearance.collectAsStateWithLifecycle()
    val detectedUrls by sessionManager.detectedUrls.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    var showUrlPickerDialog by remember { mutableStateOf(false) }
    var showContainerPickerDialog by remember { mutableStateOf(false) }
    var showDrawer by remember { mutableStateOf(false) }
    var showExtraKeysInFullscreen by remember { mutableStateOf(true) }
    var terminalViewRef by remember { mutableStateOf<AgyTerminalView?>(null) }
    var cursorMetrics by remember { mutableStateOf(CursorViewportMetrics()) }
    var terminalViewportHeightPx by remember { mutableIntStateOf(0) }
    var baseExtraKeysHeightPx by remember { mutableIntStateOf(0) }
    var currentExtraKeysHeightPx by remember { mutableIntStateOf(0) }

    BackHandler(enabled = showDrawer) {
        showDrawer = false
    }
    BackHandler(enabled = !showDrawer && isFullscreen) {
        onToggleFullscreen(false)
    }

    val stableBottomPadding = if (isFullscreen) 0.dp else bottomOverlayPadding
    val stableBottomPaddingPx = with(density) { stableBottomPadding.roundToPx() }
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val extraKeysShiftPx = (imeBottomPx - stableBottomPaddingPx).coerceAtLeast(0)
    val showExtraKeys = appearance.showExtraKeys &&
        uiState.isContainerInstalled &&
        uiState.tabs.isNotEmpty() &&
        (!isFullscreen || showExtraKeysInFullscreen)

    // Reserve constant bottom clearance for the collapsed extra-keys bar so neither IME toggle
    // nor expanding symbol rows changes the PTY dimensions (preventing TUI corruption).
    val collapsedExtraKeysReserveDp = if (showExtraKeys) {
        if (baseExtraKeysHeightPx > 0) with(density) { baseExtraKeysHeightPx.toDp() } else 81.dp
    } else {
        0.dp
    }
    val expandedExtraDeltaPx = if (showExtraKeys && baseExtraKeysHeightPx > 0) {
        (currentExtraKeysHeightPx - baseExtraKeysHeightPx).coerceAtLeast(0)
    } else {
        0
    }
    val occludedBottomPx = extraKeysShiftPx + expandedExtraDeltaPx
    val effectiveViewportHeightPx = cursorMetrics.viewportHeightPx
        .takeIf { it > 0 }
        ?: terminalViewportHeightPx
    val targetTerminalPanPx = TerminalScrollPhysics.computeCursorAwareImePanPx(
        cursorBottomPx = cursorMetrics.cursorBottomPx,
        lineHeightPx = cursorMetrics.lineHeightPx,
        viewportHeightPx = effectiveViewportHeightPx,
        occludedBottomPx = occludedBottomPx,
        comfortMarginRows = 2,
    )
    val animatedTerminalPanPx by animateIntAsState(
        targetValue = targetTerminalPanPx,
        animationSpec = tween(durationMillis = 120),
        label = "cursorAwareImePan",
    )

    LaunchedEffect(uiState.activeContainerId, uiState.isContainerInstalled) {
        val activeId = uiState.activeContainerId
        if (activeId != null &&
            uiState.isContainerInstalled &&
            uiState.tabsForContainer(activeId).isEmpty() &&
            sessionManager.shouldAutoStartContainer(activeId)
        ) {
            sessionManager.ensureSessionForActiveContainer()
        }
    }

    LaunchedEffect(isFullscreen, uiState.tabs.isEmpty()) {
        if (isFullscreen && uiState.tabs.isEmpty()) {
            onToggleFullscreen(false)
        }
    }

    LaunchedEffect(showDrawer) {
        if (showDrawer) {
            terminalViewRef?.hideSoftKeyboard()
        }
        onDrawerVisibilityChanged(showDrawer)
    }

    DisposableEffect(sessionManager) {
        onDispose {
            onDrawerVisibilityChanged(false)
            sessionManager.attachTerminalView(null)
        }
    }

    val openNewTabAction: () -> Unit = {
        if (containers.size <= 1) {
            scope.launch { sessionManager.openNewTab() }
        } else {
            showContainerPickerDialog = true
        }
    }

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
                TerminalSessionTabStrip(
                    uiState = uiState,
                    showContainerTagInTabs = containers.size > 1,
                    canCreateNewTab = containers.size > 1 || uiState.isContainerInstalled,
                    onOpenDrawer = { showDrawer = true },
                    onSelectTab = { sessionManager.switchTab(it) },
                    onCloseTab = { sessionManager.closeTab(it) },
                    onNewTab = openNewTabAction,
                )
            }

            if (uiState.hasMountChangesPendingRestart && uiState.activeContainerId != null) {
                MountRestartBanner(
                    onRestartClick = {
                        val containerId = uiState.activeContainerId ?: return@MountRestartBanner
                        scope.launch { sessionManager.restartContainerSessions(containerId) }
                    },
                )
            }

            uiState.statusBanner?.let { banner ->
                StatusBanner(text = banner)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) {
                val palette = TerminalColorSchemes.paletteFor(appearance.colorScheme)
                if (!uiState.isContainerInstalled) {
                    TerminalEmptyContainerCard(
                        containerName = uiState.activeContainerName.ifEmpty { "Ubuntu 24.04" },
                        onNavigateToContainers = onNavigateToContainers,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else if (uiState.tabs.isEmpty() && sessionManager.isPendingAutoStart(uiState.activeContainerId)) {
                    // Clean dark surface while auto-start session spins up (no flash of "打开终端")
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.backgroundColor),
                    )
                } else if (uiState.tabs.isEmpty() || activeSession == null) {
                    TerminalNoOpenTabsCard(
                        containerName = uiState.activeContainerName.ifEmpty { "Ubuntu 24.04" },
                        onOpenTerminal = openNewTabAction,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    DisposableEffect(Unit) {
                        onDispose {
                            terminalViewRef = null
                            sessionManager.attachTerminalView(null)
                        }
                    }
                    // Fixed-height terminal container: pans upward smoothly ONLY as needed so the
                    // cursor stays visible above the IME + ExtraKeysBar without resizing the PTY.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = collapsedExtraKeysReserveDp)
                            .background(palette.backgroundColor)
                            .onSizeChanged { size ->
                                terminalViewportHeightPx = size.height
                            },
                    ) {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, -animatedTerminalPanPx) },
                            factory = { ctx ->
                                AgyTerminalView(ctx).apply {
                                    applyAppearance(appearance)
                                    touchScrollMode = uiState.touchScrollMode
                                    isCtrlActive = uiState.ctrlSticky
                                    isAltActive = uiState.altSticky
                                    isShiftActive = uiState.shiftSticky
                                    onFontSizeChanged = { updatedSp ->
                                        sessionManager.updateFontSizeSp(updatedSp)
                                    }
                                    onModifierConsumed = {
                                        sessionManager.consumeStickyModifiersFromView()
                                    }
                                    onUrlClicked = { url ->
                                        sessionManager.openUrlInBrowser(url)
                                    }
                                    onCursorMetricsChanged = { metrics ->
                                        cursorMetrics = metrics
                                    }
                                    terminalViewRef = this
                                    sessionManager.attachTerminalView(this)
                                }
                            },
                            update = { view ->
                                terminalViewRef = view
                                view.applyAppearance(appearance)
                                view.touchScrollMode = uiState.touchScrollMode
                                view.isCtrlActive = uiState.ctrlSticky
                                view.isAltActive = uiState.altSticky
                                view.isShiftActive = uiState.shiftSticky
                                view.onCursorMetricsChanged = { metrics ->
                                    cursorMetrics = metrics
                                }
                                if (activeSession != null) {
                                    view.attachSession(activeSession)
                                }
                            },
                        )
                    }

                    if (isFullscreen) {
                        FullscreenFloatingControls(
                            showExtraKeysToggle = appearance.showExtraKeys && uiState.isContainerInstalled,
                            extraKeysVisible = showExtraKeysInFullscreen,
                            onToggleExtraKeys = {
                                showExtraKeysInFullscreen = !showExtraKeysInFullscreen
                            },
                            onExitFullscreen = { onToggleFullscreen(false) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .displayCutoutPadding()
                                .padding(8.dp),
                        )
                    }

                    if (uiState.touchScrollMode == TouchScrollMode.WHEEL_LOCK) {
                        ScrollLockFloatingIndicator(
                            onJumpToBottom = { terminalViewRef?.scrollToBottom() },
                            onUnlock = { sessionManager.toggleTouchScrollMode() },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = collapsedExtraKeysReserveDp + 12.dp, end = 12.dp)
                                .offset { IntOffset(0, -extraKeysShiftPx) },
                        )
                    }
                }

                if (showExtraKeys) {
                    ExtraKeysBar(
                        ctrlSticky = uiState.ctrlSticky,
                        altSticky = uiState.altSticky,
                        shiftSticky = uiState.shiftSticky,
                        touchScrollMode = uiState.touchScrollMode,
                        isExpanded = uiState.extraKeysExpanded,
                        detectedUrlCount = detectedUrls.size,
                        vibrateOnKey = appearance.vibrateOnKey,
                        onKeyPress = { keyId ->
                            if (keyId == ExtraKeyId.URLS) {
                                sessionManager.refreshDetectedUrlsFromActiveView()
                                showUrlPickerDialog = true
                            } else {
                                sessionManager.sendExtraKey(keyId)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset { IntOffset(0, -extraKeysShiftPx) }
                            .onSizeChanged { size ->
                                currentExtraKeysHeightPx = size.height
                                if (!uiState.extraKeysExpanded && size.height > 0) {
                                    baseExtraKeysHeightPx = size.height
                                }
                            },
                    )
                }
            }
        }

        // Animated Left Terminal Drawer
        TerminalSidebarDrawer(
            visible = showDrawer,
            uiState = uiState,
            canCreateNewTab = containers.size > 1 || uiState.isContainerInstalled,
            onDismiss = { showDrawer = false },
            onNewTab = {
                showDrawer = false
                openNewTabAction()
            },
            onSelectTab = { tabId ->
                sessionManager.switchTab(tabId)
                showDrawer = false
            },
            onCloseTab = { tabId ->
                sessionManager.closeTab(tabId)
            },
            onEnterFullscreen = {
                showDrawer = false
                onToggleFullscreen(true)
            },
            onRestartActiveTab = {
                showDrawer = false
                scope.launch { sessionManager.restartActiveTab() }
            },
            onOpenFileBrowser = {
                showDrawer = false
                val targetId = uiState.activeContainerId ?: containers.firstOrNull()?.id
                if (targetId != null) {
                    onOpenFileBrowser(targetId)
                }
            },
            onOpenAgySettings = {
                showDrawer = false
                val targetId = uiState.activeContainerId ?: containers.firstOrNull()?.id
                if (targetId != null) {
                    onOpenAgySettings(targetId)
                }
            },
            onNavigateToContainers = {
                showDrawer = false
                onNavigateToContainers()
            },
        )
    }

    if (showContainerPickerDialog) {
        NewTabContainerPickerDialog(
            containers = containers,
            isContainerInstalled = { container ->
                ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
            },
            onSelectInstalled = { selected ->
                showContainerPickerDialog = false
                scope.launch {
                    sessionManager.openNewTab(containerOverride = selected)
                }
            },
            onSelectUninstalled = {
                showContainerPickerDialog = false
                onNavigateToContainers()
            },
            onDismiss = { showContainerPickerDialog = false },
        )
    }

    if (showUrlPickerDialog) {
        DetectedUrlsDialog(
            urls = detectedUrls,
            onOpenUrl = { url ->
                showUrlPickerDialog = false
                sessionManager.openUrlInBrowser(url)
            },
            onCopyUrl = { url ->
                sessionManager.copyToClipboard(url)
            },
            onDismiss = { showUrlPickerDialog = false },
        )
    }
}

@Composable
private fun TerminalSessionTabStrip(
    uiState: TerminalUiState,
    showContainerTagInTabs: Boolean,
    canCreateNewTab: Boolean,
    onOpenDrawer: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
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
            SmallHeaderActionButton(
                label = "☰",
                enabled = true,
                onClick = onOpenDrawer,
            )

            if (uiState.tabs.isEmpty()) {
                if (uiState.activeContainerName.isNotEmpty()) {
                    StatusPill(
                        text = uiState.activeContainerName,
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
                    items(uiState.tabs, key = { it.tabId }) { tab ->
                        val selected = tab.tabId == uiState.activeTabId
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
                        val chipLabel = if (showContainerTagInTabs && tab.containerName.isNotBlank()) {
                            "${tab.title} · ${tab.containerName}"
                        } else {
                            tab.title
                        }

                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                            border = BorderStroke(0.75.dp, borderColor),
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable { onSelectTab(tab.tabId) }
                                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (tab.isRunning) running else error),
                                )
                                Text(
                                    text = chipLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) accent else MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(
                                        max = if (showContainerTagInTabs) 160.dp else 124.dp,
                                    ),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .clickable { onCloseTab(tab.tabId) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "×",
                                        fontSize = 13.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SmallHeaderActionButton(
                label = "+",
                enabled = canCreateNewTab,
                onClick = onNewTab,
            )
        }
    }
}

@Composable
private fun TerminalSidebarDrawer(
    visible: Boolean,
    uiState: TerminalUiState,
    canCreateNewTab: Boolean,
    onDismiss: () -> Unit,
    onNewTab: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onEnterFullscreen: () -> Unit,
    onRestartActiveTab: () -> Unit,
    onOpenFileBrowser: () -> Unit,
    onOpenAgySettings: () -> Unit,
    onNavigateToContainers: () -> Unit,
) {
    val accent = AgySemanticColors.accentColor()
    val running = AgySemanticColors.runningColor()
    val error = AgySemanticColors.errorColor()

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
                    ),
            )
        }

        AnimatedVisibility(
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
                                text = "终端工作台",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (uiState.activeContainerName.isNotEmpty()) {
                                Text(
                                    text = uiState.activeContainerName,
                                    fontSize = 12.sp,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        SmallHeaderActionButton(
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
                                    text = "会话列表 (${uiState.tabs.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                if (canCreateNewTab) {
                                    Text(
                                        text = "+ 新建终端",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(onClick = onNewTab)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        if (uiState.tabs.isEmpty()) {
                            item {
                                Text(
                                    text = "暂无活动终端会话",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        } else {
                            items(uiState.tabs, key = { it.tabId }) { tab ->
                                val selected = tab.tabId == uiState.activeTabId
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
                                            .clickable { onSelectTab(tab.tabId) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (tab.isRunning) running else error),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tab.title,
                                                fontSize = 13.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) accent else MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = tab.containerName,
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
                                                .clickable { onCloseTab(tab.tabId) },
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
                            DrawerActionRow(
                                title = "全屏模式",
                                subtitle = "隐藏系统栏与顶部标签",
                                enabled = uiState.isContainerInstalled && uiState.tabs.isNotEmpty(),
                                onClick = onEnterFullscreen,
                            )
                        }
                        item {
                            DrawerActionRow(
                                title = "重启当前终端",
                                subtitle = "重新加载挂载目录与环境变量",
                                enabled = uiState.isContainerInstalled && uiState.activeTab != null,
                                onClick = onRestartActiveTab,
                            )
                        }
                        item {
                            DrawerActionRow(
                                title = "Agy CLI 配置编辑器",
                                subtitle = "可视化修改 settings.json 权限与外观",
                                enabled = uiState.isContainerInstalled && uiState.activeContainerId != null,
                                onClick = onOpenAgySettings,
                            )
                        }
                        item {
                            DrawerActionRow(
                                title = "打开容器文件",
                                subtitle = "浏览目录、导入或导出文件",
                                enabled = uiState.isContainerInstalled && uiState.activeContainerId != null,
                                onClick = onOpenFileBrowser,
                            )
                        }
                        item {
                            DrawerActionRow(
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
private fun DrawerActionRow(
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
private fun SmallHeaderActionButton(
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
private fun MountRestartBanner(
    onRestartClick: () -> Unit,
) {
    val warning = AgySemanticColors.warningColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(warning.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "容器挂载或镜像配置已变更，需重启终端会话生效",
            fontSize = 12.sp,
            color = warning,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(warning)
                .clickable(onClick = onRestartClick)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = "重启会话",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun StatusBanner(text: String) {
    val accent = AgySemanticColors.accentColor()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(accent.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = accent,
        )
    }
}

@Composable
private fun FullscreenFloatingControls(
    showExtraKeysToggle: Boolean,
    extraKeysVisible: Boolean,
    onToggleExtraKeys: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MiuixTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(
            0.75.dp,
            MiuixTheme.colorScheme.outline.copy(alpha = 0.35f),
        ),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showExtraKeysToggle) {
                Text(
                    text = if (extraKeysVisible) "隐藏按键" else "显示按键",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.clickable(onClick = onToggleExtraKeys),
                )
            }
            Text(
                text = "⤢ 退出",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = AgySemanticColors.accentColor(),
                modifier = Modifier.clickable(onClick = onExitFullscreen),
            )
        }
    }
}

@Composable
private fun ScrollLockFloatingIndicator(
    onJumpToBottom: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = AgySemanticColors.accentColor()
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MiuixTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "滚动锁定",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier.clickable(onClick = onUnlock),
            )
            Text(
                text = "↓ 到底部",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.clickable(onClick = onJumpToBottom),
            )
        }
    }
}

@Composable
private fun TerminalNoOpenTabsCard(
    containerName: String,
    onOpenTerminal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        colors = CardDefaults.defaultColors(),
        insideMargin = PaddingValues(20.dp),
    ) {
        Text(
            text = "终端已关闭",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "当前容器「$containerName」暂无活动终端。点击下方按钮或右上角 + 即可打开容器终端。",
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onOpenTerminal,
            colors = ButtonDefaults.buttonColorsPrimary(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "打开终端", style = MiuixTheme.textStyles.button)
        }
    }
}

@Composable
private fun TerminalEmptyContainerCard(
    containerName: String,
    onNavigateToContainers: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        colors = CardDefaults.defaultColors(),
        insideMargin = PaddingValues(20.dp),
    ) {
        Text(
            text = "容器尚未初始化",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "当前容器「$containerName」尚未安装 Ubuntu 24.04 rootfs。请前往「容器」页面在线下载或导入离线组件包。",
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onNavigateToContainers,
            colors = ButtonDefaults.buttonColorsPrimary(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "前往容器管理", style = MiuixTheme.textStyles.button)
        }
    }
}

@Composable
private fun NewTabContainerPickerDialog(
    containers: List<ContainerConfig>,
    isContainerInstalled: (ContainerConfig) -> Boolean,
    onSelectInstalled: (ContainerConfig) -> Unit,
    onSelectUninstalled: () -> Unit,
    onDismiss: () -> Unit,
) {
    val running = AgySemanticColors.runningColor()
    val warning = AgySemanticColors.warningColor()

    WindowDialog(
        show = true,
        title = "新建终端标签 · 选择容器",
        summary = "点击已安装容器即可新建终端会话；未安装容器将跳转容器页",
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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            0.75.dp,
                            if (installed) running.copy(alpha = 0.35f)
                            else MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (installed) {
                                        onSelectInstalled(container)
                                    } else {
                                        onSelectUninstalled()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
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
                            StatusPill(
                                text = if (installed) "已安装" else "未安装",
                                color = if (installed) running else warning,
                            )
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
private fun DetectedUrlsDialog(
    urls: List<String>,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = AgySemanticColors.accentColor()
    val running = AgySemanticColors.runningColor()

    WindowDialog(
        show = true,
        title = "终端检测到的链接",
        summary = "点击可直接在浏览器中打开 Google OAuth 登录或回调链接",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (urls.isEmpty()) {
                Text(
                    text = "当前终端缓冲区暂未检测到 HTTP/HTTPS 链接。运行 agy 登录时打印的链接会自动出现在这里，也可直接在终端中单击链接打开。",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(urls, key = { it }) { url ->
                        val oauth = TerminalUrlDetector.isOAuthUrl(url)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MiuixTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                0.75.dp,
                                if (oauth) running.copy(alpha = 0.5f) else MiuixTheme.colorScheme.outline.copy(alpha = 0.2f),
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUrl(url) }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (oauth) {
                                    StatusPill(text = "OAuth 登录链接", color = running)
                                }
                                SelectionContainer {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 120.dp)
                                            .verticalScroll(rememberScrollState()),
                                    ) {
                                        Text(
                                            text = url,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = accent,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "复制",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier
                                            .clickable { onCopyUrl(url) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                    Text(
                                        text = "浏览器打开",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = accent,
                                        modifier = Modifier
                                            .clickable { onOpenUrl(url) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                Text(
                    text = "关闭",
                    style = MiuixTheme.textStyles.button,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
