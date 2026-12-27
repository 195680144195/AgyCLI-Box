package com.msls1441.agyclibox.terminal

import android.net.Uri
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.msls1441.agyclibox.engine.ContainerFileManager
import com.msls1441.agyclibox.engine.ContainerPaths
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.ContainerLauncherMode
import com.msls1441.agyclibox.ui.components.EmptySessionContainerLauncher
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Menu
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Primary Terminal tab screen hosting:
 * 1. HyperOS 4 Miuix top bar (`GlassIconButton` + `GlassScrollableTabRow` session tabs).
 * 2. Animated HyperOS 4 Left Terminal Drawer (`Card` / `BasicComponent` / `ArrowPreference`).
 * 3. Preserved [AgyTerminalView] inside [AndroidView] (untouched terminal emulator core).
 * 4. Preserved [ExtraKeysBar] (untouched bottom shortcut bar).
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
    onOpenContainerSettings: (String) -> Unit = {},
    onOpenAgentConfig: (String) -> Unit = {},
    onDrawerVisibilityChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val uiState by sessionManager.uiState.collectAsStateWithLifecycle()
    val activeSession by sessionManager.activeSession.collectAsStateWithLifecycle()
    val appearance by sessionManager.appearance.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    var showContainerPickerDialog by remember { mutableStateOf(false) }
    var showDrawer by remember { mutableStateOf(false) }
    var showExtraKeysInFullscreen by remember { mutableStateOf(true) }
    var terminalViewRef by remember { mutableStateOf<AgyTerminalView?>(null) }
    var cursorMetrics by remember { mutableStateOf(CursorViewportMetrics()) }
    var terminalViewportHeightPx by remember { mutableIntStateOf(0) }
    var currentExtraKeysHeightPx by remember { mutableIntStateOf(0) }

    val attachFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val activeContainerId = uiState.activeContainerId
        val targetContainer = containers.firstOrNull { it.id == activeContainerId }
            ?: containers.firstOrNull()
            ?: return@rememberLauncherForActivityResult
        val agycliGuestDir = targetContainer.mounts
            .firstOrNull { it.enabled && it.isDefault && it.guestPath.isNotBlank() }
            ?.guestPath
            ?: "/root/agycli"

        scope.launch {
            val importedPaths = mutableListOf<String>()
            var failMessage: String? = null
            uris.forEachIndexed { idx, uri ->
                val rawName = ContainerFileManager.resolveDisplayName(context, uri)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: "attach-${System.currentTimeMillis()}-$idx"
                val result = ContainerFileManager.importFromUri(
                    context = context,
                    container = targetContainer,
                    targetDirGuestPath = agycliGuestDir,
                    sourceUri = uri,
                    displayName = rawName,
                )
                result.onSuccess { entry ->
                    importedPaths += entry.guestPath
                }.onFailure { err ->
                    failMessage = err.message
                }
            }
            if (importedPaths.isNotEmpty()) {
                sessionManager.insertPathsAtCursor(importedPaths)
                val msg = when {
                    failMessage != null ->
                        "已添加 ${importedPaths.size} 个文件到 agycli，部分失败：$failMessage"
                    importedPaths.size == 1 ->
                        "已添加到 agycli 并填入路径：${importedPaths.first()}"
                    else ->
                        "已添加 ${importedPaths.size} 个文件到 agycli 并填入路径"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    "添加文件失败：${failMessage ?: "无法读取所选文件"}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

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
    val showExtraKeys = (appearance.showExtraKeys || isFullscreen) &&
        uiState.isContainerInstalled &&
        uiState.tabs.isNotEmpty() &&
        (!isFullscreen || showExtraKeysInFullscreen)

    // Deterministic constant clearance (2-row normal = 81.dp, 3-row fullscreen = 118.dp) so
    // neither IME toggle nor expanding/collapsing symbol rows EVER resizes the PTY dimensions.
    val collapsedExtraKeysReserveDp = when {
        !showExtraKeys -> 0.dp
        isFullscreen -> 118.dp
        else -> 81.dp
    }
    val baseExtraKeysExpectedPx = with(density) { collapsedExtraKeysReserveDp.roundToPx() }
    val expandedExtraDeltaPx = if (showExtraKeys && uiState.extraKeysExpanded) {
        (currentExtraKeysHeightPx - baseExtraKeysExpectedPx).coerceAtLeast(0)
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
        comfortMarginRows = 8,
    )
    val animatedTerminalPanPx by animateIntAsState(
        targetValue = targetTerminalPanPx,
        animationSpec = tween(durationMillis = 120),
        label = "cursorAwareImePan",
    )

    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            showExtraKeysInFullscreen = true
        }
    }

    LaunchedEffect(showExtraKeys) {
        if (!showExtraKeys) {
            currentExtraKeysHeightPx = 0
        }
    }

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
            .background(MiuixTheme.colorScheme.surface),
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
                if (uiState.tabs.isEmpty() && sessionManager.isPendingAutoStart(uiState.activeContainerId)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.backgroundColor),
                    )
                } else if (uiState.tabs.isEmpty() || activeSession == null) {
                    EmptySessionContainerLauncher(
                        mode = ContainerLauncherMode.CLI,
                        containers = containers,
                        activeContainerId = uiState.activeContainerId,
                        isContainerInstalled = { container ->
                            ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
                        },
                        onSelectInstalled = { selected ->
                            scope.launch {
                                sessionManager.openNewTab(containerOverride = selected)
                            }
                        },
                        onSelectUninstalled = {
                            onNavigateToContainers()
                        },
                        onNavigateToContainers = onNavigateToContainers,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    DisposableEffect(Unit) {
                        onDispose {
                            terminalViewRef = null
                            sessionManager.attachTerminalView(null)
                        }
                    }
                    // Fixed-height terminal container: untouched emulator viewport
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
                        isFullscreen = isFullscreen,
                        vibrateOnKey = appearance.vibrateOnKey,
                        onKeyPress = { keyId ->
                            when (keyId) {
                                ExtraKeyId.ATTACH_FILE -> attachFilesLauncher.launch(arrayOf("*/*"))
                                ExtraKeyId.HIDE_KEYS -> showExtraKeysInFullscreen = false
                                ExtraKeyId.EXIT_FULLSCREEN -> onToggleFullscreen(false)
                                else -> sessionManager.sendExtraKey(keyId)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset { IntOffset(0, -extraKeysShiftPx) }
                            .onSizeChanged { size ->
                                currentExtraKeysHeightPx = size.height
                            },
                    )
                } else if (isFullscreen && uiState.isContainerInstalled && uiState.tabs.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .offset { IntOffset(0, -extraKeysShiftPx) }
                            .width(120.dp)
                            .height(26.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { showExtraKeysInFullscreen = true },
                            )
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount < -10f) {
                                        showExtraKeysInFullscreen = true
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.42f)),
                        )
                    }
                }
            }
        }

        // Animated HyperOS 4 Left Terminal Drawer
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
            onOpenContainerSettings = {
                showDrawer = false
                val targetId = uiState.activeContainerId ?: containers.firstOrNull()?.id
                if (targetId != null) {
                    onOpenContainerSettings(targetId)
                }
            },
            onOpenAgentConfig = {
                showDrawer = false
                val targetId = uiState.activeContainerId ?: containers.firstOrNull()?.id
                if (targetId != null) {
                    onOpenAgentConfig(targetId)
                }
            },
            onNavigateToContainers = {
                showDrawer = false
                onNavigateToContainers()
            },
        )
    }

    // HyperOS 4 GlassDialog for Multi-Container New Terminal Picker
    var pickerInstalledMap by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(showContainerPickerDialog, containers) {
        if (showContainerPickerDialog) {
            pickerInstalledMap = withContext(Dispatchers.IO) {
                containers.associate { c ->
                    c.id to ContainerPaths.isRootfsPopulated(context.filesDir, c.id)
                }
            }
        }
    }
    GlassDialog(
        show = showContainerPickerDialog,
        backdrop = null,
        title = "新建终端标签 · 选择容器",
        summary = "点击已安装容器即可新建终端会话；未安装容器将跳转容器页",
        onDismissRequest = { showContainerPickerDialog = false },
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
                        ArrowPreference(
                            title = "${index + 1}. ${container.name}",
                            summary = container.installProfile.displayName,
                            endActions = {
                                Text(
                                    text = if (installed) "已安装" else "未安装",
                                    style = MiuixTheme.textStyles.body2,
                                    color = if (installed) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.error
                                    },
                                )
                            },
                            onClick = {
                                showContainerPickerDialog = false
                                if (installed) {
                                    scope.launch {
                                        sessionManager.openNewTab(containerOverride = container)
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
                onClick = { showContainerPickerDialog = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("取消", style = MiuixTheme.textStyles.button)
            }
        }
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
                    contentDescription = "终端工作台",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (uiState.tabs.isEmpty()) {
                Text(
                    text = uiState.activeContainerName.ifBlank { "终端" },
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                val tabColors = GlassTabRowDefaults.neutralColors()
                val tabListState = rememberLazyListState()
                val selectedIdx = uiState.tabs.indexOfFirst { it.tabId == uiState.activeTabId }
                LaunchedEffect(selectedIdx, uiState.tabs.size) {
                    if (selectedIdx in uiState.tabs.indices) {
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
                        items = uiState.tabs,
                        key = { it.tabId },
                    ) { tab ->
                        val selected = tab.tabId == uiState.activeTabId
                        val bgColor = if (selected) tabColors.selectedContainerColor else tabColors.restingContainerColor
                        val fgColor = if (selected) tabColors.selectedContentColor else tabColors.contentColor
                        val label = if (showContainerTagInTabs && tab.containerName.isNotBlank()) {
                            "${tab.title} · ${tab.containerName}"
                        } else {
                            tab.title
                        }
                        Surface(
                            onClick = { onSelectTab(tab.tabId) },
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
                                    text = label,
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
                                        .clickable(onClick = { onCloseTab(tab.tabId) }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                        contentDescription = "关闭 $label",
                                        tint = fgColor.copy(alpha = if (selected) 0.85f else 0.72f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (canCreateNewTab) {
                GlassIconButton(
                    onClick = onNewTab,
                    size = 36.dp,
                    backdrop = null,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = "新建终端",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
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
    onOpenContainerSettings: () -> Unit,
    onOpenAgentConfig: () -> Unit,
    onNavigateToContainers: () -> Unit,
) {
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
                                text = "终端工作台",
                                style = MiuixTheme.textStyles.title3,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (uiState.activeContainerName.isNotEmpty()) {
                                Text(
                                    text = uiState.activeContainerName,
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
                        item(key = "drawer_sessions_title") {
                            SmallTitle(
                                text = "会话列表 (${uiState.tabs.size})",
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }

                        item(key = "drawer_sessions_card") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                if (uiState.tabs.isEmpty()) {
                                    BasicComponent(
                                        title = "暂无活动终端会话",
                                        summary = "点击下方新建终端会话",
                                    )
                                } else {
                                    uiState.tabs.forEach { tab ->
                                        val selected = tab.tabId == uiState.activeTabId
                                        BasicComponent(
                                            title = if (selected) "${tab.title} · 当前" else tab.title,
                                            summary = "${tab.containerName} · ${if (tab.isRunning) "运行中" else "已退出"}",
                                            endActions = {
                                                IconButton(onClick = { onCloseTab(tab.tabId) }) {
                                                    Icon(
                                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                                        contentDescription = "关闭会话",
                                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            },
                                            onClick = { onSelectTab(tab.tabId) },
                                        )
                                    }
                                }
                                if (canCreateNewTab) {
                                    ArrowPreference(
                                        title = "新建终端",
                                        startAction = {
                                            Icon(
                                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.primary,
                                                modifier = Modifier.padding(end = 10.dp).size(20.dp),
                                            )
                                        },
                                        onClick = onNewTab,
                                    )
                                }
                            }
                        }

                        item(key = "drawer_actions_title") {
                            SmallTitle(
                                text = "快捷操作",
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }

                        item(key = "drawer_actions_card") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                ArrowPreference(
                                    title = "全屏模式",
                                    summary = "隐藏系统栏与顶部标签",
                                    enabled = uiState.isContainerInstalled && uiState.tabs.isNotEmpty(),
                                    onClick = onEnterFullscreen,
                                )
                                ArrowPreference(
                                    title = "重启当前终端",
                                    summary = "重新加载挂载目录与环境变量",
                                    enabled = uiState.isContainerInstalled && uiState.activeTab != null,
                                    onClick = onRestartActiveTab,
                                )
                                ArrowPreference(
                                    title = "当前容器设置",
                                    summary = "启动参数、自动启动 Agent 与多 Agent 配置",
                                    enabled = uiState.activeContainerId != null,
                                    onClick = onOpenContainerSettings,
                                )
                                ArrowPreference(
                                    title = "Agent 配置文件编辑器",
                                    summary = "可视化编辑 Agy / Codex / Claude 配置文件",
                                    enabled = uiState.isContainerInstalled && uiState.activeContainerId != null,
                                    onClick = onOpenAgentConfig,
                                )
                                ArrowPreference(
                                    title = "打开容器文件",
                                    summary = "浏览目录、导入或导出文件",
                                    enabled = uiState.isContainerInstalled && uiState.activeContainerId != null,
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
private fun MountRestartBanner(
    onRestartClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        BasicComponent(
            title = "挂载或镜像配置已变更",
            summary = "需重启终端会话生效",
            endActions = {
                TextButton(
                    text = "重启会话",
                    onClick = onRestartClick,
                )
            },
        )
    }
}

@Composable
private fun StatusBanner(text: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        BasicComponent(title = text)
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
