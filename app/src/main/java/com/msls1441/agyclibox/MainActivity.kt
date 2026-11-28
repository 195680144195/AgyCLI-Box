package com.msls1441.agyclibox

import android.app.Application
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.engine.ContainerRepairManager
import com.msls1441.agyclibox.engine.MirrorSyncManager
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.StartupTab
import com.msls1441.agyclibox.model.ThemeMode
import com.msls1441.agyclibox.service.ContainerKeepAliveService
import com.msls1441.agyclibox.terminal.TerminalSessionManager
import com.msls1441.agyclibox.terminal.TerminalTabScreen
import com.msls1441.agyclibox.ui.about.AboutScreen
import com.msls1441.agyclibox.ui.components.LiquidGlassBottomBar
import com.msls1441.agyclibox.ui.components.MainTab
import com.msls1441.agyclibox.ui.container.ContainersScreen
import com.msls1441.agyclibox.ui.files.ContainerFileBrowserScreen
import com.msls1441.agyclibox.ui.onboarding.OnboardingScreen
import com.msls1441.agyclibox.ui.settings.SettingsScreen
import com.msls1441.agyclibox.ui.theme.AgyCliBoxTheme
import com.msls1441.agyclibox.ui.theme.isDarkThemeActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AgyCliBoxApp

    val settingsRepository: SettingsRepository = app.settingsRepository
    val containerRepository: ContainerRepository = app.containerRepository

    val containerManager = ContainerManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
    )
    val mirrorSyncManager = MirrorSyncManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
    )
    val repairManager = ContainerRepairManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
    )
    val terminalSessionManager = TerminalSessionManager(
        context = app,
        containerRepository = containerRepository,
        settingsRepository = settingsRepository,
        containerManager = containerManager,
    )

    override fun onCleared() {
        terminalSessionManager.shutdownAll()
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

    var manualOnboardingStep by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.TERMINAL) }
    var initializedStartupTab by rememberSaveable { mutableStateOf(false) }
    var isTerminalFullscreen by rememberSaveable { mutableStateOf(false) }
    var isTerminalDrawerOpen by rememberSaveable { mutableStateOf(false) }
    var isFileBrowserOpen by rememberSaveable { mutableStateOf(false) }
    var fileBrowserInitialContainerId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAboutScreen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (selectedTab != MainTab.TERMINAL) {
            isTerminalFullscreen = false
            isTerminalDrawerOpen = false
        }
    }

    val inFullscreen = isTerminalFullscreen &&
        !isFileBrowserOpen &&
        !showAboutScreen &&
        selectedTab == MainTab.TERMINAL &&
        settingsState?.onboardingCompleted == true &&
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

    val loadedSettings = settingsState

    LaunchedEffect(loadedSettings) {
        val currentSettings = loadedSettings ?: return@LaunchedEffect
        if (!initializedStartupTab) {
            initializedStartupTab = true
            selectedTab = when (currentSettings.startupTab) {
                StartupTab.TERMINAL -> MainTab.TERMINAL
                StartupTab.CONTAINERS -> MainTab.CONTAINERS
            }
        }
    }

    // Keep ForegroundService synchronized with active sessions / settings
    LaunchedEffect(
        loadedSettings?.onboardingCompleted,
        loadedSettings?.keepAliveEnabled,
        loadedSettings?.wakeLockEnabled,
        loadedSettings?.wifiLockEnabled,
        activeContainer?.id,
        activeContainer?.name,
        terminalUiState.tabs.size,
        statuses,
    ) {
        val settings = loadedSettings ?: return@LaunchedEffect
        if (!settings.onboardingCompleted) return@LaunchedEffect
        val runningContainers = statuses.values.count { it.state == ContainerState.RUNNING }
        val activeSessions = terminalUiState.tabs.size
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
        } else if (!settings.keepAliveEnabled) {
            runCatching {
                ContainerKeepAliveService.stop(context)
            }
        }
    }

    AgyCliBoxTheme(themeMode = activeThemeMode) {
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
        if (showOnboarding) {
            OnboardingScreen(
                settings = settings,
                containerRepository = viewModel.containerRepository,
                settingsRepository = viewModel.settingsRepository,
                containerManager = viewModel.containerManager,
                initialStep = manualOnboardingStep ?: 0,
                onCompleted = { manualOnboardingStep = null },
            )
        } else {
            val density = LocalDensity.current
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0
            val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
            val reserveBottomBarPadding = !isFileBrowserOpen &&
                !showAboutScreen &&
                !isTerminalFullscreen
            val showBottomBar = reserveBottomBarPadding &&
                !(selectedTab == MainTab.TERMINAL && (isImeVisible || isTerminalDrawerOpen))

            // Reserve clearance above the floating capsule Liquid Glass bar
            val bottomOverlayPadding = if (reserveBottomBarPadding) {
                GlassNavigationBarDefaults.Height + navBarBottomDp + 24.dp
            } else {
                0.dp
            }

            val surfaceColor = MiuixTheme.colorScheme.surface
            val useBackdropCapture = settings.liquidGlassEnabled && isRuntimeShaderSupported()
            val backdrop = if (useBackdropCapture) {
                rememberLayerBackdrop {
                    drawRect(surfaceColor)
                    drawContent()
                }
            } else {
                null
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // Main tab content layer — captured into LayerBackdrop for real-time Liquid Glass blur.
                // Never wrap TerminalTabScreen in HorizontalPager or verticalScroll.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (backdrop != null && showBottomBar) {
                                Modifier.layerBackdrop(backdrop)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (showAboutScreen) {
                        AboutScreen(
                            onBack = { showAboutScreen = false },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (isFileBrowserOpen) {
                        ContainerFileBrowserScreen(
                            containers = containers,
                            statuses = statuses,
                            initialContainerId = fileBrowserInitialContainerId ?: activeContainer?.id,
                            onClose = { isFileBrowserOpen = false },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        when (selectedTab) {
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
                                        isFileBrowserOpen = true
                                    },
                                    onDrawerVisibilityChanged = { isTerminalDrawerOpen = it },
                                )
                            }

                            MainTab.CONTAINERS -> {
                                ContainersScreen(
                                    containers = containers,
                                    activeContainer = activeContainer,
                                    statuses = statuses,
                                    containerRepository = viewModel.containerRepository,
                                    containerManager = viewModel.containerManager,
                                    repairManager = viewModel.repairManager,
                                    bottomOverlayPadding = bottomOverlayPadding,
                                    onOpenInTerminal = { containerId, launchAgy ->
                                        selectedTab = MainTab.TERMINAL
                                        scope.launch {
                                            viewModel.containerRepository.setActiveContainer(containerId)
                                            viewModel.terminalSessionManager.ensureSessionForContainer(
                                                containerId = containerId,
                                                launchAgy = launchAgy,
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
                                        }
                                    },
                                    onStopContainer = { containerId ->
                                        scope.launch {
                                            viewModel.terminalSessionManager.stopContainerSessions(containerId)
                                            viewModel.containerManager.stopContainer(containerId)
                                        }
                                    },
                                    onOpenFileBrowser = { containerId ->
                                        fileBrowserInitialContainerId = containerId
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

                // Floating capsule Liquid Glass bottom navigation bar
                LiquidGlassBottomBar(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    backdrop = backdrop,
                    liquidGlassEnabled = settings.liquidGlassEnabled,
                    visible = showBottomBar,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
