package com.msls1441.agyclibox

import android.app.Application
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.engine.AppUpdateChecker
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.engine.ContainerRepairManager
import com.msls1441.agyclibox.engine.MirrorSyncManager
import com.msls1441.agyclibox.engine.ProotProcessRunner
import com.msls1441.agyclibox.engine.UpdateCheckOutcome
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.StartupTab
import com.msls1441.agyclibox.model.ThemeMode
import com.msls1441.agyclibox.service.ContainerKeepAliveService
import com.msls1441.agyclibox.terminal.TerminalSessionManager
import com.msls1441.agyclibox.terminal.TerminalTabScreen
import com.msls1441.agyclibox.ui.about.AboutScreen
import com.msls1441.agyclibox.ui.components.BrowserUrlActionSheet
import com.msls1441.agyclibox.ui.components.BrowserUrlPromptQueue
import com.msls1441.agyclibox.ui.components.LiquidGlassBottomBar
import com.msls1441.agyclibox.ui.components.MainTab
import com.msls1441.agyclibox.ui.components.UpdateAvailableDialog
import com.msls1441.agyclibox.ui.container.ContainerSettingsScreen
import com.msls1441.agyclibox.ui.container.ContainersScreen
import com.msls1441.agyclibox.ui.container.CreateContainerScreen
import com.msls1441.agyclibox.ui.files.ContainerFileBrowserScreen
import com.msls1441.agyclibox.ui.onboarding.OnboardingScreen
import com.msls1441.agyclibox.ui.settings.AgentConfigEditorScreen
import com.msls1441.agyclibox.ui.settings.SettingsScreen
import com.msls1441.agyclibox.ui.theme.AgyCliBoxTheme
import com.msls1441.agyclibox.ui.theme.isDarkThemeActive
import com.msls1441.agyclibox.webui.WebUiPhase
import com.msls1441.agyclibox.webui.WebUiSessionManager
import com.msls1441.agyclibox.webui.WebUiTabScreen
import com.msls1441.agyclibox.webui.WebUiWebViewPool
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AgyCliBoxApp

    val settingsRepository: SettingsRepository = app.settingsRepository
    val containerRepository: ContainerRepository = app.containerRepository

    private val sharedProcessRunner = ProotProcessRunner(app)

    val containerManager = ContainerManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
        processRunner = sharedProcessRunner,
    )
    val mirrorSyncManager = MirrorSyncManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
        processRunner = sharedProcessRunner,
    )
    val repairManager = ContainerRepairManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
        processRunner = sharedProcessRunner,
    )
    val browserUrlPrompts = BrowserUrlPromptQueue()

    val terminalSessionManager = TerminalSessionManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
        containerManager = containerManager,
        onRequestOpenUrl = { url -> browserUrlPrompts.enqueue(url) },
    )
    val webUiSessionManager = WebUiSessionManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
        containerManager = containerManager,
        onRequestOpenUrl = { url -> browserUrlPrompts.enqueue(url) },
    )

    fun deleteContainerSafely(containerId: String) {
        viewModelScope.launch {
            webUiSessionManager.stopContainerWebUi(containerId)
            terminalSessionManager.stopContainerSessions(containerId)
            containerManager.deleteContainer(containerId)
            containerRepository.ensureDefaultContainer()
        }
    }

    override fun onCleared() {
        webUiSessionManager.shutdownAll()
        terminalSessionManager.shutdownAll()
        runCatching { ContainerKeepAliveService.stop(app) }
        super.onCleared()
    }
}

/**
 * Main entry activity for AgyCLI Box.
 * Author: Gemini&msls1441
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AgyCliBoxRoot(activity = this, viewModel = viewModel)
        }
    }
}

@Composable
private fun AgyCliBoxRoot(
    activity: ComponentActivity,
    viewModel: MainViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settingsState by viewModel.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = null)
    val containers by viewModel.containerRepository.containers
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val activeContainer by viewModel.containerRepository.activeContainer
        .collectAsStateWithLifecycle(initialValue = null)
    val statuses by viewModel.containerRepository.statuses
        .collectAsStateWithLifecycle()
    val terminalUiState by viewModel.terminalSessionManager.uiState
        .collectAsStateWithLifecycle()
    val webUiState by viewModel.webUiSessionManager.uiState
        .collectAsStateWithLifecycle()
    val pendingBrowserUrl by viewModel.browserUrlPrompts.currentUrl
        .collectAsStateWithLifecycle()

    val webUiViewPool = remember { WebUiWebViewPool() }
    DisposableEffect(Unit) {
        onDispose { webUiViewPool.destroyAll() }
    }

    var manualOnboardingStep by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf<MainTab?>(null) }
    var isWebUiFullscreen by rememberSaveable { mutableStateOf(false) }
    var isWebUiDrawerOpen by rememberSaveable { mutableStateOf(false) }
    var isTerminalFullscreen by rememberSaveable { mutableStateOf(false) }
    var isTerminalDrawerOpen by rememberSaveable { mutableStateOf(false) }
    var isFileBrowserOpen by rememberSaveable { mutableStateOf(false) }
    var fileBrowserInitialContainerId by rememberSaveable { mutableStateOf<String?>(null) }
    var fileBrowserInitialPath by rememberSaveable { mutableStateOf<String?>(null) }
    var isContainerSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var containerSettingsId by rememberSaveable { mutableStateOf<String?>(null) }
    var isAgentConfigEditorOpen by rememberSaveable { mutableStateOf(false) }
    var agentConfigContainerId by rememberSaveable { mutableStateOf<String?>(null) }
    var agentConfigAgentId by rememberSaveable { mutableStateOf<String?>(null) }
    var isCreateContainerOpen by rememberSaveable { mutableStateOf(false) }
    var pendingContainerSetup by remember { mutableStateOf<Pair<String, OfflinePackageSpec?>?>(null) }
    var pendingAgentManagerContainerId by remember { mutableStateOf<String?>(null) }
    var showAboutScreen by rememberSaveable { mutableStateOf(false) }

    var keepBrowserSheetBackdrop by remember { mutableStateOf(false) }
    val browserSheetVisible = !pendingBrowserUrl.isNullOrBlank()
    SideEffect {
        if (browserSheetVisible && !keepBrowserSheetBackdrop) {
            keepBrowserSheetBackdrop = true
        }
    }

    // Update check states (shared across startup auto-check, Settings, and About)
    var pendingUpdateDialog by remember { mutableStateOf<UpdateCheckOutcome.UpdateAvailable?>(null) }
    var lastRenderedUpdateDialog by remember { mutableStateOf<UpdateCheckOutcome.UpdateAvailable?>(null) }
    SideEffect {
        val currentPending = pendingUpdateDialog
        if (currentPending != null && lastRenderedUpdateDialog !== currentPending) {
            lastRenderedUpdateDialog = currentPending
        }
    }
    val effectiveUpdateDialog = pendingUpdateDialog ?: lastRenderedUpdateDialog
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var startupUpdateChecked by rememberSaveable { mutableStateOf(false) }

    // Hoisted scroll & top bar states so switching tabs NEVER resets scroll or re-expands collapsed top bars
    val containersListState = rememberLazyListState()
    val containersTopBarState = rememberTopAppBarState()
    val settingsListState = rememberLazyListState()
    val settingsTopBarState = rememberTopAppBarState()

    val loadedSettings = settingsState
    val effectiveTab = selectedTab ?: when (loadedSettings?.startupTab) {
        StartupTab.GUI -> MainTab.GUI
        StartupTab.CONTAINERS -> MainTab.CONTAINERS
        else -> MainTab.TERMINAL
    }

    fun triggerUpdateCheck(manual: Boolean) {
        val currentSettings = loadedSettings ?: return
        if (isCheckingUpdate) return
        val channel = currentSettings.effectiveUpdateChannel(BuildConfig.VERSION_NAME)
        scope.launch {
            isCheckingUpdate = true
            val result = AppUpdateChecker.checkForUpdate(
                currentVersion = BuildConfig.VERSION_NAME,
                channel = channel,
                proxyConfig = currentSettings.proxyConfig,
            )
            isCheckingUpdate = false
            result.onSuccess { outcome ->
                when (outcome) {
                    is UpdateCheckOutcome.UpdateAvailable -> {
                        if (manual || outcome.release.tagName != currentSettings.ignoredUpdateTag) {
                            pendingUpdateDialog = outcome
                        }
                    }
                    is UpdateCheckOutcome.UpToDate -> {
                        if (manual) {
                            Toast.makeText(
                                context,
                                "当前已是${channel.displayName}最新 (v${BuildConfig.VERSION_NAME})",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            }.onFailure { err ->
                if (manual) {
                    Toast.makeText(
                        context,
                        "检查更新失败：${err.message ?: "网络异常"}",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(loadedSettings?.onboardingCompleted, loadedSettings?.autoCheckUpdateOnStart) {
        val currentSettings = loadedSettings ?: return@LaunchedEffect
        if (currentSettings.onboardingCompleted &&
            currentSettings.autoCheckUpdateOnStart &&
            !startupUpdateChecked
        ) {
            startupUpdateChecked = true
            delay(1500L)
            triggerUpdateCheck(manual = false)
        }
    }

    LaunchedEffect(effectiveTab) {
        if (effectiveTab != MainTab.TERMINAL) {
            isTerminalFullscreen = false
            isTerminalDrawerOpen = false
        }
        if (effectiveTab != MainTab.GUI) {
            isWebUiFullscreen = false
            isWebUiDrawerOpen = false
        }
    }

    val inAnyTabFullscreen = (effectiveTab == MainTab.TERMINAL && isTerminalFullscreen) ||
        (effectiveTab == MainTab.GUI && isWebUiFullscreen)

    val inFullscreen = inAnyTabFullscreen &&
        !isFileBrowserOpen &&
        !isContainerSettingsOpen &&
        !isAgentConfigEditorOpen &&
        !isCreateContainerOpen &&
        !showAboutScreen &&
        loadedSettings?.onboardingCompleted == true &&
        manualOnboardingStep == null

    DisposableEffect(inFullscreen) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (inFullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (inFullscreen) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val activeThemeMode = settingsState?.themeMode ?: ThemeMode.SYSTEM
    val isDark = isDarkThemeActive(activeThemeMode)

    LaunchedEffect(isDark) {
        val barStyle = if (isDark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        activity.enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle,
        )
    }

    LaunchedEffect(Unit) {
        viewModel.containerRepository.ensureDefaultContainer()
    }

    // Keep ForegroundService synchronized with active running sessions / settings
    LaunchedEffect(
        loadedSettings?.onboardingCompleted,
        loadedSettings?.keepAliveEnabled,
        loadedSettings?.wakeLockEnabled,
        loadedSettings?.wifiLockEnabled,
        activeContainer?.id,
        activeContainer?.name,
        terminalUiState.tabs,
        webUiState.runningContainerCount,
        statuses,
    ) {
        val settings = loadedSettings ?: return@LaunchedEffect
        if (!settings.onboardingCompleted) return@LaunchedEffect
        val runningContainers = statuses.values.count { it.state == ContainerState.RUNNING }
        val activeSessions = terminalUiState.tabs.count { it.isRunning } + webUiState.runningContainerCount
        if (settings.keepAliveEnabled && (runningContainers > 0 || activeSessions > 0)) {
            runCatching {
                ContainerKeepAliveService.startOrUpdate(
                    context = context,
                    activeContainerName = activeContainer?.name ?: "Ubuntu 24.04",
                    activeContainers = runningContainers.coerceAtLeast(1),
                    activeSessions = activeSessions,
                    wakeLock = settings.wakeLockEnabled,
                    wifiLock = settings.wifiLockEnabled,
                )
            }
        } else {
            runCatching {
                ContainerKeepAliveService.stop(context)
            }
        }
    }

    AgyCliBoxTheme(
        themeMode = activeThemeMode,
        glassBlurEnabled = loadedSettings?.liquidGlassEnabled ?: true,
    ) {
        val settings = loadedSettings
        if (settings == null) {
            // Avoid flashing OnboardingScreen during the initial DataStore read
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MiuixTheme.colorScheme.surface),
            )
            return@AgyCliBoxTheme
        }
        val showOnboarding = !settings.onboardingCompleted || manualOnboardingStep != null
        val surfaceColor = MiuixTheme.colorScheme.surface
        val useBackdropCapture = settings.liquidGlassEnabled && isRuntimeShaderSupported()
        val rootOverlayBackdrop = if (useBackdropCapture) {
            rememberLayerBackdrop(backgroundColor = surfaceColor)
        } else {
            null
        }
        val guiSurfaceBackdrop = if (useBackdropCapture) {
            rememberLayerBackdrop(backgroundColor = surfaceColor)
        } else {
            null
        }

        // Root Scaffold hosts global Miuix Glass overlays (GlassDialog, GlassBottomSheet, GlassDropdownPreference)
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
        ) {
            if (showOnboarding) {
                BackHandler(enabled = manualOnboardingStep != null) {
                    manualOnboardingStep = null
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (rootOverlayBackdrop != null && (browserSheetVisible || keepBrowserSheetBackdrop || effectiveUpdateDialog != null)) {
                                Modifier.layerBackdrop(rootOverlayBackdrop)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    OnboardingScreen(
                        settings = settings,
                        containerRepository = viewModel.containerRepository,
                        settingsRepository = viewModel.settingsRepository,
                        containerManager = viewModel.containerManager,
                        initialStep = manualOnboardingStep ?: 0,
                        onCompleted = { manualOnboardingStep = null },
                    )
                }
            } else {
                val atTopLevelScreen = !showAboutScreen &&
                    !isContainerSettingsOpen &&
                    !isAgentConfigEditorOpen &&
                    !isCreateContainerOpen &&
                    !isFileBrowserOpen &&
                    pendingBrowserUrl == null &&
                    !(effectiveTab == MainTab.GUI && (isWebUiFullscreen || isWebUiDrawerOpen)) &&
                    !(effectiveTab == MainTab.TERMINAL && (isTerminalFullscreen || isTerminalDrawerOpen))
                // Move task to background instead of finishing MainActivity so active PRoot terminals
                // and keep-alive service stay alive when pressing system Back to return to Home.
                BackHandler(enabled = atTopLevelScreen) {
                    activity.moveTaskToBack(true)
                }

                val density = LocalDensity.current
                val isImeVisible = WindowInsets.ime.getBottom(density) > 0
                val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
                val hasOverlayOpen = showAboutScreen ||
                    isContainerSettingsOpen ||
                    isAgentConfigEditorOpen ||
                    isCreateContainerOpen ||
                    isFileBrowserOpen
                // Keep bottom overlay padding stable even while subpage overlays slide over the main layer,
                // so underlying pages (GUI / Settings / Containers / Terminal) never jump or re-layout.
                val reserveBottomBarPadding = !inAnyTabFullscreen
                val showBottomBar = reserveBottomBarPadding &&
                    !(effectiveTab == MainTab.TERMINAL && (isImeVisible || isTerminalDrawerOpen)) &&
                    !(effectiveTab == MainTab.GUI && (isImeVisible || isWebUiDrawerOpen))

                // Reserve clearance above the floating capsule Liquid Glass bar
                val bottomOverlayPadding = if (reserveBottomBarPadding) {
                    GlassNavigationBarDefaults.Height + navBarBottomDp + 24.dp
                } else {
                    0.dp
                }

                val backdrop = if (useBackdropCapture) {
                    rememberLayerBackdrop(backgroundColor = surfaceColor)
                } else {
                    null
                }
                val bottomBarVisible = showBottomBar && !hasOverlayOpen
                var keepBottomBarBackdrop by remember { mutableStateOf(bottomBarVisible) }
                LaunchedEffect(bottomBarVisible) {
                    if (bottomBarVisible) {
                        keepBottomBarBackdrop = true
                    } else {
                        delay(320L)
                        keepBottomBarBackdrop = false
                    }
                }
                val tabTransition = updateTransition(targetState = effectiveTab, label = "mainTabTransition")
                val guiMountedInTransition = tabTransition.currentState == MainTab.GUI ||
                    tabTransition.targetState == MainTab.GUI
                val backdropForActiveTab = if (guiMountedInTransition) guiSurfaceBackdrop else backdrop
                val globalOverlayActive = browserSheetVisible || keepBrowserSheetBackdrop || effectiveUpdateDialog != null
                val captureRootForGlobalOverlay = rootOverlayBackdrop != null &&
                    globalOverlayActive &&
                    !(guiMountedInTransition && !hasOverlayOpen)

                val activeUpdateChannel = settings.effectiveUpdateChannel(BuildConfig.VERSION_NAME)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (captureRootForGlobalOverlay) {
                                Modifier.layerBackdrop(rootOverlayBackdrop!!)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (guiMountedInTransition && guiSurfaceBackdrop != null && (keepBottomBarBackdrop || globalOverlayActive)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(surfaceColor)
                                .layerBackdrop(guiSurfaceBackdrop),
                        )
                    }

                // Base Main Tabs Layer — stays mounted when subpages slide in on top, preserving
                // exact scroll positions and active TerminalView without flicker or reset-to-top.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!guiMountedInTransition && backdrop != null && keepBottomBarBackdrop) {
                                Modifier.layerBackdrop(backdrop)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    tabTransition.AnimatedContent(
                        transitionSpec = {
                            val movingRight = targetState.ordinal >= initialState.ordinal
                            val enter = fadeIn(tween(200)) + slideInHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                            ) { width -> if (movingRight) width / 14 else -width / 14 }
                            val exit = fadeOut(tween(150)) + slideOutHorizontally(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                            ) { width -> if (movingRight) -width / 14 else width / 14 }
                            enter togetherWith exit
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) { tab ->
                        when (tab) {
                            MainTab.GUI -> {
                                WebUiTabScreen(
                                    sessionManager = viewModel.webUiSessionManager,
                                    webViewPool = webUiViewPool,
                                    containers = containers,
                                    isDarkTheme = isDark,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    isFullscreen = isWebUiFullscreen,
                                    onToggleFullscreen = { isWebUiFullscreen = it },
                                    onNavigateToContainers = { selectedTab = MainTab.CONTAINERS },
                                    onOpenTerminalWithCommand = { containerId, command ->
                                        selectedTab = MainTab.TERMINAL
                                        scope.launch {
                                            viewModel.containerRepository.setActiveContainer(containerId)
                                            if (command != null) {
                                                val existingTabs = viewModel.terminalSessionManager.uiState.value
                                                    .tabsForContainer(containerId)
                                                if (existingTabs.isEmpty()) {
                                                    val target = viewModel.containerRepository.getContainer(containerId)
                                                    viewModel.terminalSessionManager.openNewTab(
                                                        containerOverride = target,
                                                        initialCommand = command,
                                                    )
                                                } else {
                                                    viewModel.terminalSessionManager.ensureSessionForContainer(
                                                        containerId = containerId,
                                                        launchAgy = false,
                                                    )
                                                    viewModel.terminalSessionManager.sendText(command)
                                                }
                                            } else {
                                                viewModel.terminalSessionManager.ensureSessionForContainer(
                                                    containerId = containerId,
                                                    launchAgy = false,
                                                )
                                            }
                                        }
                                    },
                                    onOpenFileBrowser = { containerId ->
                                        fileBrowserInitialContainerId = containerId
                                        fileBrowserInitialPath = null
                                        isFileBrowserOpen = true
                                    },
                                    onOpenContainerSettings = { containerId ->
                                        containerSettingsId = containerId
                                        isContainerSettingsOpen = true
                                    },
                                    onOpenAgentConfig = { containerId ->
                                        agentConfigContainerId = containerId
                                        agentConfigAgentId = null
                                        isAgentConfigEditorOpen = true
                                    },
                                    onDrawerVisibilityChanged = { isWebUiDrawerOpen = it },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            MainTab.TERMINAL -> {
                                TerminalTabScreen(
                                    sessionManager = viewModel.terminalSessionManager,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onNavigateToContainers = { selectedTab = MainTab.CONTAINERS },
                                    modifier = Modifier.fillMaxSize(),
                                    containers = containers,
                                    isFullscreen = isTerminalFullscreen,
                                    onToggleFullscreen = { isTerminalFullscreen = it },
                                    onOpenFileBrowser = { containerId ->
                                        fileBrowserInitialContainerId = containerId
                                        fileBrowserInitialPath = null
                                        isFileBrowserOpen = true
                                    },
                                    onOpenContainerSettings = { containerId ->
                                        containerSettingsId = containerId
                                        isContainerSettingsOpen = true
                                    },
                                    onOpenAgentConfig = { containerId ->
                                        agentConfigContainerId = containerId
                                        agentConfigAgentId = null
                                        isAgentConfigEditorOpen = true
                                    },
                                    onDrawerVisibilityChanged = { isTerminalDrawerOpen = it },
                                )
                            }

                            MainTab.CONTAINERS -> {
                                ContainersScreen(
                                    containers = containers,
                                    activeContainer = activeContainer,
                                    statuses = statuses,
                                    crossContainerShare = settings.crossContainerShare,
                                    containerRepository = viewModel.containerRepository,
                                    containerManager = viewModel.containerManager,
                                    repairManager = viewModel.repairManager,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    listState = containersListState,
                                    topBarState = containersTopBarState,
                                    pendingSetupRequest = pendingContainerSetup,
                                    onConsumePendingSetup = { pendingContainerSetup = null },
                                    pendingAgentManagerContainerId = pendingAgentManagerContainerId,
                                    onConsumePendingAgentManager = { pendingAgentManagerContainerId = null },
                                    onOpenCreateContainer = { isCreateContainerOpen = true },
                                    onOpenContainerSettings = { containerId ->
                                        containerSettingsId = containerId
                                        isContainerSettingsOpen = true
                                    },
                                    onOpenInTerminal = { containerId, launchAgentId ->
                                        selectedTab = MainTab.TERMINAL
                                        scope.launch {
                                            viewModel.containerRepository.setActiveContainer(containerId)
                                            viewModel.terminalSessionManager.ensureSessionForContainer(
                                                containerId = containerId,
                                                launchAgentId = launchAgentId,
                                            )
                                        }
                                    },
                                    onStartContainer = { containerId ->
                                        scope.launch {
                                            viewModel.containerManager.startContainer(containerId)
                                            viewModel.containerRepository.setActiveContainer(containerId)
                                            viewModel.terminalSessionManager.ensureSessionForContainer(
                                                containerId = containerId,
                                                launchAgy = false,
                                            )
                                        }
                                    },
                                    onRestartSessionsForContainer = { containerId ->
                                        selectedTab = MainTab.TERMINAL
                                        scope.launch {
                                            viewModel.terminalSessionManager.restartContainerSessions(containerId)
                                            if (viewModel.webUiSessionManager.uiState.value.sessions[containerId]?.phase == WebUiPhase.RUNNING) {
                                                webUiViewPool.evict(containerId)
                                                viewModel.webUiSessionManager.startForContainer(containerId, forceRestart = true)
                                            }
                                        }
                                    },
                                    onRestartAllSessions = {
                                        selectedTab = MainTab.TERMINAL
                                        scope.launch {
                                            viewModel.terminalSessionManager.restartAllRunningSessions()
                                            val runningWebUis = viewModel.webUiSessionManager.uiState.value.sessions
                                                .filterValues { it.phase == WebUiPhase.RUNNING }
                                                .keys
                                            for (cid in runningWebUis) {
                                                webUiViewPool.evict(cid)
                                                viewModel.webUiSessionManager.startForContainer(cid, forceRestart = true)
                                            }
                                        }
                                    },
                                    onStopContainer = { containerId ->
                                        scope.launch {
                                            webUiViewPool.evict(containerId)
                                            viewModel.webUiSessionManager.stopContainerWebUi(containerId)
                                            viewModel.terminalSessionManager.stopContainerSessions(containerId)
                                            viewModel.containerManager.stopContainer(containerId)
                                        }
                                    },
                                    onDeleteContainer = { containerId ->
                                        webUiViewPool.evict(containerId)
                                        viewModel.deleteContainerSafely(containerId)
                                    },
                                    onUpdateCrossContainerShare = { nextShare ->
                                        scope.launch {
                                            viewModel.settingsRepository.setCrossContainerShare(nextShare)
                                        }
                                    },
                                    onOpenFileBrowser = { containerId, initialPath ->
                                        fileBrowserInitialContainerId = containerId
                                        fileBrowserInitialPath = initialPath
                                        isFileBrowserOpen = true
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            MainTab.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    containers = containers,
                                    activeContainer = activeContainer,
                                    statuses = statuses,
                                    settingsRepository = viewModel.settingsRepository,
                                    containerManager = viewModel.containerManager,
                                    mirrorSyncManager = viewModel.mirrorSyncManager,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    listState = settingsListState,
                                    topBarState = settingsTopBarState,
                                    isCheckingUpdate = isCheckingUpdate,
                                    onCheckUpdate = { triggerUpdateCheck(manual = true) },
                                    onOpenOnboarding = { startStep ->
                                        manualOnboardingStep = startStep
                                    },
                                    onOpenAbout = { showAboutScreen = true },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }

                // Floating capsule Liquid Glass bottom navigation bar (below overlay subpages)
                LiquidGlassBottomBar(
                    selectedTab = effectiveTab,
                    onSelectTab = { selectedTab = it },
                    backdrop = backdropForActiveTab,
                    liquidGlassEnabled = settings.liquidGlassEnabled,
                    visible = showBottomBar && !hasOverlayOpen,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                // Subtle HyperOS push scrim behind active secondary subpage
                AnimatedVisibility(
                    visible = hasOverlayOpen,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f)),
                    )
                }

                // Secondary Subpage Overlay 1: Container File Browser
                AnimatedVisibility(
                    visible = isFileBrowserOpen,
                    enter = slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                    ) { it } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ) { it } + fadeOut(tween(160)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    ContainerFileBrowserScreen(
                        containers = containers,
                        statuses = statuses,
                        initialContainerId = fileBrowserInitialContainerId ?: activeContainer?.id,
                        initialPath = fileBrowserInitialPath ?: "/root",
                        crossContainerShare = settings.crossContainerShare,
                        onInsertPathsToTerminal = { containerId, paths ->
                            isFileBrowserOpen = false
                            selectedTab = MainTab.TERMINAL
                            scope.launch {
                                val activeTab = viewModel.terminalSessionManager.uiState.value.activeTab
                                if (activeTab == null || activeTab.containerId != containerId) {
                                    viewModel.containerRepository.setActiveContainer(containerId)
                                    viewModel.terminalSessionManager.ensureSessionForContainer(
                                        containerId = containerId,
                                        launchAgy = false,
                                    )
                                }
                                viewModel.terminalSessionManager.insertPathsAtCursor(paths)
                            }
                        },
                        onClose = {
                            isFileBrowserOpen = false
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Secondary Subpage Overlay 2: Per-Container Settings
                AnimatedVisibility(
                    visible = isContainerSettingsOpen,
                    enter = slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                    ) { it } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ) { it } + fadeOut(tween(160)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val targetContainer = containers.firstOrNull { it.id == containerSettingsId }
                        ?: activeContainer
                    val targetStatus = targetContainer?.let { c ->
                        statuses[c.id] ?: ContainerStatus(
                            containerId = c.id,
                            state = if (c.rootfsInstalled) ContainerState.STOPPED else ContainerState.NOT_INSTALLED,
                            diskUsageBytes = c.cachedDiskUsageBytes,
                            agyInstalled = c.agyInstalled,
                            installedAgents = c.effectiveCachedAgents(),
                        )
                    } ?: ContainerStatus(containerId = "")

                    ContainerSettingsScreen(
                        container = targetContainer,
                        status = targetStatus,
                        legacyGlobalAgyArgs = settings.agyLaunchArgs,
                        containerRepository = viewModel.containerRepository,
                        containerManager = viewModel.containerManager,
                        onOpenAgentConfigEditor = { cid, agentId ->
                            agentConfigContainerId = cid
                            agentConfigAgentId = agentId
                            isAgentConfigEditorOpen = true
                        },
                        onOpenAgentManager = { c ->
                            isContainerSettingsOpen = false
                            selectedTab = MainTab.CONTAINERS
                            pendingAgentManagerContainerId = c.id
                        },
                        onLaunchAgentInTerminal = { cid, agentId ->
                            selectedTab = MainTab.TERMINAL
                            scope.launch {
                                viewModel.containerRepository.setActiveContainer(cid)
                                viewModel.terminalSessionManager.ensureSessionForContainer(
                                    containerId = cid,
                                    launchAgentId = agentId,
                                )
                            }
                        },
                        onClose = { isContainerSettingsOpen = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Secondary Subpage Overlay 3: Unified Multi-Agent Config Editor (slides over Container Settings too)
                AnimatedVisibility(
                    visible = isAgentConfigEditorOpen,
                    enter = slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                    ) { it } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ) { it } + fadeOut(tween(160)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AgentConfigEditorScreen(
                        containers = containers,
                        statuses = statuses,
                        initialContainerId = agentConfigContainerId ?: activeContainer?.id,
                        initialAgentId = agentConfigAgentId,
                        onRestartContainerSessions = { containerId ->
                            isContainerSettingsOpen = false
                            scope.launch {
                                if (viewModel.terminalSessionManager.uiState.value.tabsForContainer(containerId).isNotEmpty()) {
                                    viewModel.terminalSessionManager.restartContainerSessions(containerId)
                                }
                                val webUiPhase = viewModel.webUiSessionManager.uiState.value.sessions[containerId]?.phase
                                if (webUiPhase == WebUiPhase.RUNNING || webUiPhase == WebUiPhase.STARTING) {
                                    viewModel.webUiSessionManager.startForContainer(containerId, forceRestart = true)
                                    webUiViewPool.evict(containerId)
                                }
                                if (effectiveTab != MainTab.GUI) {
                                    selectedTab = MainTab.TERMINAL
                                }
                            }
                        },
                        onClose = { isAgentConfigEditorOpen = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Secondary Subpage Overlay 3: About Page
                AnimatedVisibility(
                    visible = showAboutScreen,
                    enter = slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                    ) { it } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ) { it } + fadeOut(tween(160)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AboutScreen(
                        currentChannel = activeUpdateChannel,
                        isCheckingUpdate = isCheckingUpdate,
                        onCheckUpdate = { triggerUpdateCheck(manual = true) },
                        onOpenUrl = { url -> viewModel.browserUrlPrompts.enqueue(url) },
                        onBack = { showAboutScreen = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Secondary Subpage Overlay 4: Create Container Full-Screen Page
                AnimatedVisibility(
                    visible = isCreateContainerOpen,
                    enter = slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                    ) { it } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ) { it } + fadeOut(tween(160)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val cacheSnapshot = remember(isCreateContainerOpen) {
                        viewModel.containerManager.getCachedRootfsInfo()
                    }
                    CreateContainerScreen(
                        defaultMirror = settings.defaultMirrorSource,
                        defaultCustomMirrorUrl = settings.customMirrorUrl,
                        defaultProfile = settings.defaultInstallProfile,
                        cachedRootfs = cacheSnapshot,
                        existingContainerCount = containers.size,
                        onClose = { isCreateContainerOpen = false },
                        onSubmit = { req ->
                            isCreateContainerOpen = false
                            scope.launch {
                                val created = viewModel.containerManager.createContainer(
                                    name = req.name,
                                    profile = req.profile,
                                    selectedAgents = req.selectedAgents,
                                    mirrorSource = req.mirror,
                                    customMirrorUrl = req.customMirrorUrl,
                                    activate = true,
                                )
                                if (req.startSetupNow) {
                                    pendingContainerSetup = created.id to req.offlineSpec
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                }
            }

            // Global Miuix GlassBottomSheet & GlassDialog hosted in root Scaffold
            val globalBackdrop = if (!showOnboarding &&
                effectiveTab == MainTab.GUI &&
                !showAboutScreen &&
                !isContainerSettingsOpen &&
                !isAgentConfigEditorOpen &&
                !isCreateContainerOpen &&
                !isFileBrowserOpen
            ) {
                guiSurfaceBackdrop
            } else {
                rootOverlayBackdrop
            }

            BrowserUrlActionSheet(
                url = pendingBrowserUrl,
                backdrop = globalBackdrop,
                onDismiss = { viewModel.browserUrlPrompts.dismissCurrent() },
                onDismissFinished = {
                    if (pendingBrowserUrl.isNullOrBlank()) {
                        keepBrowserSheetBackdrop = false
                    }
                },
            )

            UpdateAvailableDialog(
                show = pendingUpdateDialog != null,
                update = effectiveUpdateDialog,
                backdrop = globalBackdrop,
                onDismiss = { pendingUpdateDialog = null },
                onDismissFinished = {
                    if (pendingUpdateDialog == null) {
                        lastRenderedUpdateDialog = null
                    }
                },
                onIgnoreVersion = { ignoredTag ->
                    scope.launch {
                        viewModel.settingsRepository.setIgnoredUpdateTag(ignoredTag)
                    }
                    Toast.makeText(context, "已忽略版本 $ignoredTag", Toast.LENGTH_SHORT).show()
                },
                onOpenUrl = { url -> viewModel.browserUrlPrompts.enqueue(url) },
            )
        }
    }
}
