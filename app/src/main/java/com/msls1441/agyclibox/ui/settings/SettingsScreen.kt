package com.msls1441.agyclibox.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.BuildConfig
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.engine.MirrorSyncManager
import com.msls1441.agyclibox.model.AppSettings
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.ProxyConfig
import com.msls1441.agyclibox.model.SetupPhase
import com.msls1441.agyclibox.model.SetupProgress
import com.msls1441.agyclibox.model.StartupTab
import com.msls1441.agyclibox.model.TerminalColorScheme
import com.msls1441.agyclibox.model.ThemeMode
import com.msls1441.agyclibox.model.UpdateChannel
import com.msls1441.agyclibox.service.ContainerKeepAliveService
import com.msls1441.agyclibox.terminal.FontDownloadProgress
import com.msls1441.agyclibox.terminal.TerminalFontCategory
import com.msls1441.agyclibox.terminal.TerminalFontManager
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.components.querySafDocumentMeta
import com.msls1441.agyclibox.ui.onboarding.PermissionHelpers
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    containers: List<ContainerConfig>,
    activeContainer: ContainerConfig?,
    statuses: Map<String, ContainerStatus>,
    settingsRepository: SettingsRepository,
    containerManager: ContainerManager,
    mirrorSyncManager: MirrorSyncManager,
    bottomOverlayPadding: Dp,
    onOpenOnboarding: (startStep: Int) -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    topBarState: TopAppBarState = rememberTopAppBarState(),
    isCheckingUpdate: Boolean = false,
    onCheckUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val contentBackdrop = rememberGlassBackdrop()
    val pageBackdrop = rememberGlassBackdrop()
    val scrollBehavior = MiuixScrollBehavior(state = topBarState)

    LaunchedEffect(topBarState.heightOffsetLimit) {
        val limit = topBarState.heightOffsetLimit
        if (limit >= 0f || limit <= -Float.MAX_VALUE / 2f) return@LaunchedEffect
        when {
            listState.canScrollBackward && topBarState.heightOffset != limit -> {
                topBarState.heightOffset = limit
                if (topBarState.contentOffset == 0f) {
                    topBarState.contentOffset = limit
                }
            }
            !listState.canScrollBackward &&
                !listState.isScrollInProgress &&
                topBarState.heightOffset < 0f &&
                topBarState.heightOffset > limit -> {
                topBarState.heightOffset = 0f
                topBarState.contentOffset = 0f
            }
        }
    }

    LaunchedEffect(listState.canScrollBackward, listState.canScrollForward, listState.isScrollInProgress) {
        if (!listState.canScrollBackward &&
            !listState.canScrollForward &&
            !listState.isScrollInProgress &&
            topBarState.heightOffset != 0f
        ) {
            topBarState.heightOffset = 0f
            topBarState.contentOffset = 0f
        }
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

    // Clone container dialog state
    var showCloneDialog by remember { mutableStateOf(false) }
    var showCloneProgressDialog by remember { mutableStateOf(false) }
    var cloneProgress by remember { mutableStateOf(SetupProgress()) }
    val cloneLogs = remember { mutableStateListOf<String>() }

    // Mirror sync log dialog state
    var showMirrorSyncDialog by remember { mutableStateOf(false) }
    var isSyncingMirror by remember { mutableStateOf(false) }
    var mirrorSyncFailed by remember { mutableStateOf(false) }
    var mirrorSyncTitle by remember { mutableStateOf("同步 APT 镜像源") }
    val mirrorSyncLogs = remember { mutableStateListOf<String>() }

    // Custom mirror URL dialog
    var showCustomMirrorDialog by remember { mutableStateOf(false) }

    // Proxy sheet
    var showProxySheet by remember { mutableStateOf(false) }

    // Terminal font picker & on-demand download sheet
    var showFontPickerSheet by remember { mutableStateOf(false) }
    var downloadingFontId by remember { mutableStateOf<String?>(null) }
    var fontDownloadProgress by remember { mutableStateOf(FontDownloadProgress()) }
    var fontDownloadError by remember { mutableStateOf<String?>(null) }
    var fontDownloadJob by remember { mutableStateOf<Job?>(null) }
    var fontCacheVersion by remember { mutableIntStateOf(0) }

    // Keep pageBackdrop attached through each overlay's exit animation via onDismissFinished
    var keepCloneBackdrop by remember { mutableStateOf(false) }
    if (showCloneDialog) keepCloneBackdrop = true
    var keepCloneProgressBackdrop by remember { mutableStateOf(false) }
    if (showCloneProgressDialog) keepCloneProgressBackdrop = true
    var keepMirrorSyncBackdrop by remember { mutableStateOf(false) }
    if (showMirrorSyncDialog) keepMirrorSyncBackdrop = true
    var keepCustomMirrorBackdrop by remember { mutableStateOf(false) }
    if (showCustomMirrorDialog) keepCustomMirrorBackdrop = true
    var keepProxyBackdrop by remember { mutableStateOf(false) }
    if (showProxySheet) keepProxyBackdrop = true
    var keepFontPickerBackdrop by remember { mutableStateOf(false) }
    if (showFontPickerSheet) keepFontPickerBackdrop = true

    val anyOverlayActive = keepCloneBackdrop ||
        keepCloneProgressBackdrop ||
        keepMirrorSyncBackdrop ||
        keepCustomMirrorBackdrop ||
        keepProxyBackdrop ||
        keepFontPickerBackdrop

    val localFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val (displayName, _) = querySafDocumentMeta(context, uri, "custom-font.ttf")
            scope.launch {
                val res = TerminalFontManager.importLocalFont(context, uri, displayName)
                res.onSuccess { cleanName ->
                    settingsRepository.setTerminalAppearance(
                        settings.terminalAppearance.copy(
                            fontId = TerminalFontManager.ID_CUSTOM_LOCAL,
                            customFontName = cleanName,
                        ),
                    )
                    fontCacheVersion++
                    fontDownloadError = null
                    showFontPickerSheet = false
                    Toast.makeText(context, "已导入并应用本地字体：$cleanName", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    val msg = err.message ?: "本地字体导入失败"
                    fontDownloadError = msg
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val offlinePackagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val (displayName, sizeBytes) = querySafDocumentMeta(context, uri, "offline-package.tar.gz")
            val spec = OfflinePackageSpec(
                sourceUriOrPath = uri.toString(),
                sourceType = OfflinePackageSourceType.SAF_URI,
                displayName = displayName,
                sizeBytes = sizeBytes,
            )
            scope.launch {
                settingsRepository.setOfflineFallback(
                    preferOffline = settings.preferOfflineFallback,
                    spec = spec,
                )
            }
        }
    }

    fun triggerMirrorSync(mirror: MirrorSource, customUrl: String) {
        scope.launch {
            settingsRepository.setDefaultMirrorSource(mirror, customUrl)
            val target = activeContainer
            if (target != null) {
                mirrorSyncLogs.clear()
                mirrorSyncTitle = "同步镜像源：${mirror.displayName}"
                isSyncingMirror = true
                mirrorSyncFailed = false
                showMirrorSyncDialog = true
                val res = mirrorSyncManager.updateAndSyncMirror(
                    containerId = target.id,
                    mirrorSource = mirror,
                    customMirrorUrl = customUrl,
                    runAptUpdate = true,
                    onLog = { line -> scope.launch { mirrorSyncLogs += line } },
                )
                isSyncingMirror = false
                if (res.isFailure) {
                    mirrorSyncFailed = true
                    mirrorSyncLogs += "[Error] ${res.exceptionOrNull()?.message ?: "Sync failed"}"
                }
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .then(if (pageBackdrop != null && anyOverlayActive) Modifier.layerBackdrop(pageBackdrop) else Modifier),
        topBar = {
            GlassTopAppBar(
                title = "设置",
                subtitle = activeContainer?.let { "当前容器：${it.name}" } ?: "全局配置",
                isContentScrolled = listState.canScrollBackward,
                backdrop = contentBackdrop,
                progressiveBlur = contentBackdrop != null,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = bottomOverlayPadding + 24.dp,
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. Container Management (Main Container & Clone)
                item(key = "sec_container_title") { SmallTitle(text = "容器管理") }
                item(key = "sec_container_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        if (containers.isEmpty()) {
                            GlassDropdownPreference(
                                items = listOf("暂无容器"),
                                selectedIndex = 0,
                                title = "当前主容器",
                                summary = "暂无可用容器，请先在「容器」页面创建",
                                backdrop = contentBackdrop,
                                enabled = false,
                                onSelectedIndexChange = {},
                            )
                        } else {
                            val activeIdx = containers.indexOfFirst { it.id == activeContainer?.id }.coerceAtLeast(0)
                            val resolvedActive = activeContainer ?: containers[activeIdx]
                            GlassDropdownPreference(
                                items = containers.map { it.name },
                                selectedIndex = activeIdx,
                                title = "当前主容器",
                                summary = "${resolvedActive.name} · ${resolvedActive.installProfile.displayName}",
                                backdrop = contentBackdrop,
                                onSelectedIndexChange = { idx ->
                                    val chosen = containers.getOrNull(idx) ?: return@GlassDropdownPreference
                                    if (chosen.id != activeContainer?.id) {
                                        scope.launch { containerManager.switchContainer(chosen.id) }
                                    }
                                },
                            )
                        }
                        ArrowPreference(
                            title = "克隆容器",
                            summary = if (installedContainers.isEmpty()) {
                                "暂无已安装容器，请先在「容器」页面完成部署"
                            } else {
                                "完整复制已安装容器的系统环境与配置（可克隆 ${installedContainers.size} 个）"
                            },
                            onClick = { showCloneDialog = true },
                        )
                    }
                }

                // 2. Mirror Source & Proxy
                item(key = "sec_network_title") { SmallTitle(text = "镜像源与网络代理") }
                item(key = "sec_network_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val mirrors = MirrorSource.entries
                        val currentMirror = activeContainer?.mirrorSource ?: settings.defaultMirrorSource
                        val currentCustomUrl = activeContainer?.customMirrorUrl?.ifBlank { settings.customMirrorUrl }
                            ?: settings.customMirrorUrl
                        GlassDropdownPreference(
                            items = mirrors.map { it.displayName },
                            selectedIndex = mirrors.indexOf(currentMirror).coerceAtLeast(0),
                            title = "Ubuntu APT 镜像源（双向同步）",
                            summary = currentMirror.resolveAptBaseUrl(currentCustomUrl),
                            backdrop = contentBackdrop,
                            onSelectedIndexChange = { idx ->
                                val chosen = mirrors[idx]
                                if (chosen == MirrorSource.CUSTOM) {
                                    showCustomMirrorDialog = true
                                } else {
                                    triggerMirrorSync(chosen, currentCustomUrl)
                                }
                            },
                        )
                        if (currentMirror == MirrorSource.CUSTOM) {
                            ArrowPreference(
                                title = "自定义镜像源地址",
                                summary = currentCustomUrl.ifBlank { "点击配置 Ubuntu Ports URL" },
                                onClick = { showCustomMirrorDialog = true },
                            )
                        }
                        ArrowPreference(
                            title = "网络代理 (Clash / HTTP / SOCKS5)",
                            summary = if (settings.proxyConfig.enabled) {
                                val active = listOf(
                                    settings.proxyConfig.httpProxy,
                                    settings.proxyConfig.httpsProxy,
                                    settings.proxyConfig.socksProxy,
                                ).firstOrNull { it.isNotBlank() } ?: "已启用"
                                "已启用：$active"
                            } else {
                                "未启用（直连 / 系统 VPN）"
                            },
                            onClick = { showProxySheet = true },
                        )
                    }
                }

                // 3. Offline Fallback
                item(key = "sec_offline_title") { SmallTitle(text = "离线组件包兜底") }
                item(key = "sec_offline_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            checked = settings.preferOfflineFallback,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    settingsRepository.setOfflineFallback(enabled)
                                }
                            },
                            title = "优先使用离线组件包兜底",
                            summary = "在线镜像不可达时提示并优先选用本地缓存离线包",
                        )
                        ArrowPreference(
                            title = "默认离线组件包文件",
                            summary = settings.lastOfflinePackage?.let {
                                "${it.displayName} (${formatBytes(it.sizeBytes)})"
                            } ?: "未配置（点击通过系统文件选择器选择）",
                            onClick = {
                                offlinePackagePicker.launch(
                                    arrayOf(
                                        "application/gzip",
                                        "application/x-gzip",
                                        "application/x-xz",
                                        "application/x-tar",
                                        "application/zip",
                                        "application/octet-stream",
                                        "*/*",
                                    ),
                                )
                            },
                        )
                    }
                }

                // 4. Keep-Alive & System Permissions
                item(key = "sec_keepalive_title") { SmallTitle(text = "后台保活与系统权限") }
                item(key = "sec_keepalive_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            checked = settings.keepAliveEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    settingsRepository.setKeepAlive(enabled = enabled)
                                    if (!enabled) {
                                        runCatching {
                                            ContainerKeepAliveService.stop(context)
                                        }
                                    }
                                }
                            },
                            title = "前台保活服务 (ForegroundService)",
                            summary = "在通知栏驻留容器运行状态，减少后台回收概率",
                        )
                        SwitchPreference(
                            checked = settings.wakeLockEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    settingsRepository.setKeepAlive(wakeLock = enabled)
                                }
                            },
                            title = "CPU 唤醒锁 (WakeLock)",
                            summary = "熄屏期间保持 CPU 运行长耗时安装或编译任务",
                        )
                        SwitchPreference(
                            checked = settings.wifiLockEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    settingsRepository.setKeepAlive(wifiLock = enabled)
                                }
                            },
                            title = "Wi-Fi 高性能锁 (WifiLock)",
                            summary = "保持 SSH 与 agy 模型请求网络不断连",
                        )
                        ArrowPreference(
                            title = "关闭子进程限制指南 (Phantom Process Killer)",
                            summary = "Android 12+ 解除 32 子进程杀进程限制与开发者选项跳转",
                            onClick = { onOpenOnboarding(3) },
                        )
                        ArrowPreference(
                            title = "重新打开初始引导 (Onboarding)",
                            summary = "重新检查存储权限、HyperOS 自启动、电池策略与容器向导",
                            onClick = { onOpenOnboarding(0) },
                        )
                        ArrowPreference(
                            title = "小米 HyperOS 自启动与省电策略",
                            summary = "快速跳转系统安全中心设置",
                            onClick = { PermissionHelpers.openMiuiBatteryStrategySettings(context) },
                        )
                    }
                }

                // 5. Terminal & Appearance
                item(key = "sec_appearance_title") { SmallTitle(text = "终端与外观") }
                item(key = "sec_appearance_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val appearance = settings.terminalAppearance
                        SliderPreference(
                            value = appearance.fontSizeSp.toFloat(),
                            onValueChange = { newVal ->
                                val spVal = newVal.toInt().coerceIn(appearance.minFontSizeSp, appearance.maxFontSizeSp)
                                if (spVal != appearance.fontSizeSp) {
                                    scope.launch {
                                        settingsRepository.setTerminalAppearance(
                                            appearance.copy(fontSizeSp = spVal),
                                        )
                                    }
                                }
                            },
                            title = "终端字体大小",
                            summary = "也可在终端界面双指捏合实时缩放",
                            valueText = "${appearance.fontSizeSp} sp",
                            valueRange = appearance.minFontSizeSp.toFloat()..appearance.maxFontSizeSp.toFloat(),
                            steps = appearance.maxFontSizeSp - appearance.minFontSizeSp - 1,
                        )
                        val schemes = TerminalColorScheme.entries
                        GlassDropdownPreference(
                            items = schemes.map { it.displayName },
                            selectedIndex = schemes.indexOf(appearance.colorScheme).coerceAtLeast(0),
                            title = "终端配色方案",
                            backdrop = contentBackdrop,
                            onSelectedIndexChange = { idx ->
                                scope.launch {
                                    settingsRepository.setTerminalAppearance(
                                        appearance.copy(colorScheme = schemes[idx]),
                                    )
                                }
                            },
                        )
                        ArrowPreference(
                            title = "终端字体",
                            summary = TerminalFontManager.resolveDisplayName(
                                appearance.fontId,
                                appearance.customFontName,
                            ),
                            onClick = {
                                fontDownloadError = null
                                fontCacheVersion++
                                showFontPickerSheet = true
                            },
                        )
                        SwitchPreference(
                            checked = appearance.showExtraKeys,
                            onCheckedChange = { show ->
                                scope.launch {
                                    settingsRepository.setTerminalAppearance(
                                        appearance.copy(showExtraKeys = show),
                                    )
                                }
                            },
                            title = "显示终端扩展快捷键栏",
                            summary = "包含 ESC / TAB / CTRL / ALT / SHIFT / 方向键 / 滚动 / 文件 / 回车",
                        )
                        val themeModes = ThemeMode.entries
                        val themeLabels = listOf("跟随系统", "浅色模式", "深色模式")
                        GlassDropdownPreference(
                            items = themeLabels,
                            selectedIndex = themeModes.indexOf(settings.themeMode).coerceAtLeast(0),
                            title = "应用主题模式",
                            backdrop = contentBackdrop,
                            onSelectedIndexChange = { idx ->
                                scope.launch {
                                    settingsRepository.setThemeMode(themeModes[idx])
                                }
                            },
                        )
                        SwitchPreference(
                            checked = settings.liquidGlassEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    settingsRepository.setLiquidGlassEnabled(enabled)
                                }
                            },
                            title = "HyperOS 4 玻璃模糊材质",
                            summary = "Android 13+ 启用实时玻璃背景模糊，低版本自动使用原生实色回退",
                        )
                        val startupTabs = StartupTab.entries
                        GlassDropdownPreference(
                            items = startupTabs.map { it.displayName },
                            selectedIndex = startupTabs.indexOf(settings.startupTab).coerceAtLeast(0),
                            title = "启动默认页面",
                            backdrop = contentBackdrop,
                            onSelectedIndexChange = { idx ->
                                scope.launch {
                                    settingsRepository.setStartupTab(startupTabs[idx])
                                }
                            },
                        )
                    }
                }

                // 6. Update & About Entry
                item(key = "sec_about_title") { SmallTitle(text = "更新与关于") }
                item(key = "sec_about_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val channels = UpdateChannel.entries
                        val activeChannel = settings.effectiveUpdateChannel(BuildConfig.VERSION_NAME)
                        GlassDropdownPreference(
                            items = channels.map { it.displayName },
                            selectedIndex = channels.indexOf(activeChannel).coerceAtLeast(0),
                            title = "更新通道",
                            summary = when (activeChannel) {
                                UpdateChannel.STABLE -> "仅接收正式版发布通知"
                                UpdateChannel.BETA -> "接收测试版 (Beta) 与最新正式版通知"
                            },
                            backdrop = contentBackdrop,
                            onSelectedIndexChange = { idx ->
                                scope.launch {
                                    settingsRepository.setUpdateChannel(channels[idx])
                                }
                            },
                        )
                        SwitchPreference(
                            checked = settings.autoCheckUpdateOnStart,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    settingsRepository.setAutoCheckUpdateOnStart(enabled)
                                }
                            },
                            title = "启动时自动检查更新",
                            summary = "发现所选通道的新版本时弹窗提示",
                        )
                        ArrowPreference(
                            title = if (isCheckingUpdate) "正在检查更新..." else "检查更新",
                            summary = "当前版本 v${BuildConfig.VERSION_NAME} · ${activeChannel.displayName}通道",
                            enabled = !isCheckingUpdate,
                            onClick = onCheckUpdate,
                        )
                        ArrowPreference(
                            title = "关于 AgyCLI Box",
                            summary = "v${BuildConfig.VERSION_NAME} · GitHub 仓库与设备信息",
                            onClick = onOpenAbout,
                        )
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

    // 1. Clone Container GlassDialog — key on installed IDs only so background status ticks never wipe edits
    val installedIds = remember(installedContainers) { installedContainers.map { it.id } }
    var cloneSourceIdx by remember(installedIds) {
        mutableIntStateOf(
            installedContainers.indexOfFirst { it.id == activeContainer?.id }.coerceAtLeast(0),
        )
    }
    val cloneNewNameState = rememberTextFieldState("")
    var activateAfterClone by remember { mutableStateOf(true) }
    LaunchedEffect(showCloneDialog) {
        if (showCloneDialog && installedContainers.isNotEmpty()) {
            val idx = installedContainers.indexOfFirst { it.id == activeContainer?.id }.coerceAtLeast(0)
            cloneSourceIdx = idx
            cloneNewNameState.edit { replace(0, length, "${installedContainers[idx].name} 副本") }
            activateAfterClone = true
        }
    }

    GlassDialog(
        show = showCloneDialog,
        backdrop = pageBackdrop,
        title = "克隆容器",
        summary = "复制选定容器的 rootfs、软件配置与挂载目录生成新容器",
        onDismissRequest = { showCloneDialog = false },
        onDismissFinished = { if (!showCloneDialog) keepCloneBackdrop = false },
    ) {
        if (installedContainers.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "暂无已安装的容器可克隆，请先在「容器」页面完成至少一个容器的部署。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                GlassDialogButton(
                    onClick = { showCloneDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("关闭", style = MiuixTheme.textStyles.button)
                }
            }
        } else {
            val safeSourceIdx = cloneSourceIdx.coerceIn(0, installedContainers.lastIndex)
            val sourceContainer = installedContainers[safeSourceIdx]
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    installedContainers.forEachIndexed { idx, container ->
                        RadioButtonPreference(
                            title = container.name,
                            summary = container.installProfile.displayName,
                            selected = idx == safeSourceIdx,
                            onClick = {
                                val prevDefault = "${sourceContainer.name} 副本"
                                cloneSourceIdx = idx
                                val currentText = cloneNewNameState.text.toString()
                                if (currentText.isBlank() || currentText == prevDefault) {
                                    cloneNewNameState.edit {
                                        replace(0, length, "${container.name} 副本")
                                    }
                                }
                            },
                        )
                    }
                }

                GlassTextField(
                    state = cloneNewNameState,
                    label = "新容器名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        checked = activateAfterClone,
                        onCheckedChange = { activateAfterClone = it },
                        title = "克隆完成后设为当前主容器",
                    )
                }

                val trimmedName = cloneNewNameState.text.toString().trim()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { showCloneDialog = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            val targetSourceId = sourceContainer.id
                            val targetNewName = trimmedName
                            val targetActivate = activateAfterClone
                            showCloneDialog = false
                            cloneLogs.clear()
                            cloneProgress = SetupProgress(
                                phase = SetupPhase.PREPARING,
                                progressFraction = 0.02f,
                                message = "正在准备克隆「${sourceContainer.name}」...",
                            )
                            showCloneProgressDialog = true
                            scope.launch {
                                try {
                                    containerManager.cloneContainer(
                                        sourceContainerId = targetSourceId,
                                        newName = targetNewName,
                                        activate = targetActivate,
                                    ).collect { progress ->
                                        cloneProgress = progress
                                        progress.logLine?.let { cloneLogs += it }
                                    }
                                    if (cloneProgress.phase != SetupPhase.COMPLETED && cloneProgress.phase != SetupPhase.FAILED) {
                                        cloneProgress = cloneProgress.copy(phase = SetupPhase.COMPLETED, progressFraction = 1f)
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (t: Throwable) {
                                    val err = t.message ?: t.javaClass.simpleName
                                    cloneProgress = cloneProgress.copy(phase = SetupPhase.FAILED, message = err)
                                    cloneLogs += "[Error] $err"
                                }
                            }
                        },
                        enabled = trimmedName.isNotEmpty(),
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("开始克隆", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // 2. Clone Container Progress GlassDialog
    val cloneFinished = cloneProgress.phase == SetupPhase.COMPLETED ||
        cloneProgress.phase == SetupPhase.FAILED
    GlassDialog(
        show = showCloneProgressDialog,
        backdrop = pageBackdrop,
        title = when (cloneProgress.phase) {
            SetupPhase.COMPLETED -> "容器克隆完成"
            SetupPhase.FAILED -> "容器克隆失败"
            else -> "正在克隆容器"
        },
        summary = cloneProgress.message.ifBlank { "准备克隆容器..." },
        onDismissRequest = { if (cloneFinished) showCloneProgressDialog = false },
        onDismissFinished = { if (!showCloneProgressDialog) keepCloneProgressBackdrop = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LinearProgressIndicator(
                progress = { cloneProgress.progressFraction.coerceIn(0f, 1f) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = cloneProgress.phase.name,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "${(cloneProgress.progressFraction.coerceIn(0f, 1f) * 100).toInt()}%",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            val cloneScrollState = rememberScrollState()
            LaunchedEffect(cloneLogs.size) {
                if (cloneLogs.isNotEmpty()) {
                    cloneScrollState.animateScrollTo(cloneScrollState.maxValue)
                }
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp),
            ) {
                Text(
                    text = cloneLogs.joinToString("\n").ifBlank { "正在初始化克隆任务..." },
                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .verticalScroll(cloneScrollState),
                )
            }
            cloneProgress.errorMessage?.let { errMsg ->
                Text(
                    text = errMsg,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            GlassDialogButton(
                onClick = { showCloneProgressDialog = false },
                enabled = cloneFinished,
                role = GlassDialogButtonRole.Primary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (cloneFinished) "完成" else "克隆中...",
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
    }

    // 3. Mirror Sync Log GlassDialog
    GlassDialog(
        show = showMirrorSyncDialog,
        backdrop = pageBackdrop,
        title = mirrorSyncTitle,
        summary = when {
            isSyncingMirror -> "正在同步 /etc/apt/sources.list.d/ubuntu.sources 并执行 apt-get update..."
            mirrorSyncFailed -> "镜像同步失败，请查看下方日志"
            else -> "镜像同步已完成"
        },
        onDismissRequest = { if (!isSyncingMirror) showMirrorSyncDialog = false },
        onDismissFinished = { if (!showMirrorSyncDialog) keepMirrorSyncBackdrop = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isSyncingMirror) {
                LinearProgressIndicator()
            }
            val mirrorLogScroll = rememberScrollState()
            LaunchedEffect(mirrorSyncLogs.size) {
                if (mirrorSyncLogs.isNotEmpty()) {
                    mirrorLogScroll.scrollTo(mirrorLogScroll.maxValue)
                }
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp),
            ) {
                Text(
                    text = mirrorSyncLogs.joinToString("\n").ifBlank { "正在写入 APT 配置文件..." },
                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .verticalScroll(mirrorLogScroll),
                )
            }
            GlassDialogButton(
                onClick = { showMirrorSyncDialog = false },
                enabled = !isSyncingMirror,
                role = GlassDialogButtonRole.Primary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (isSyncingMirror) "同步中..." else "完成",
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
    }

    // 4. Custom Mirror URL GlassDialog
    val customMirrorUrlState = rememberTextFieldState("")
    LaunchedEffect(showCustomMirrorDialog) {
        if (showCustomMirrorDialog) {
            val cur = activeContainer?.customMirrorUrl?.ifBlank { settings.customMirrorUrl }
                ?: settings.customMirrorUrl
            customMirrorUrlState.edit { replace(0, length, cur) }
        }
    }

    GlassDialog(
        show = showCustomMirrorDialog,
        backdrop = pageBackdrop,
        title = "自定义 Ubuntu Ports 镜像源",
        summary = "输入如 https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
        onDismissRequest = { showCustomMirrorDialog = false },
        onDismissFinished = { if (!showCustomMirrorDialog) keepCustomMirrorBackdrop = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassTextField(
                state = customMirrorUrlState,
                label = "APT 镜像 URL",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = { showCustomMirrorDialog = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = {
                        val candidate = customMirrorUrlState.text.toString().trim()
                        val valid = (candidate.startsWith("http://", ignoreCase = true) ||
                            candidate.startsWith("https://", ignoreCase = true)) &&
                            candidate.none { it.isWhitespace() || it.code < 0x20 }
                        if (!valid) {
                            Toast.makeText(context, "请输入有效的 http:// 或 https:// 镜像源 URL", Toast.LENGTH_SHORT).show()
                            return@GlassDialogButton
                        }
                        showCustomMirrorDialog = false
                        triggerMirrorSync(MirrorSource.CUSTOM, candidate)
                    },
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存并同步", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 5. Clash / HTTP / SOCKS5 Proxy Configuration GlassBottomSheet
    var proxyEnabled by remember { mutableStateOf(settings.proxyConfig.enabled) }
    val proxyHttpState = rememberTextFieldState(settings.proxyConfig.httpProxy)
    val proxyHttpsState = rememberTextFieldState(settings.proxyConfig.httpsProxy)
    val proxySocksState = rememberTextFieldState(settings.proxyConfig.socksProxy)
    val proxyNoProxyState = rememberTextFieldState(
        settings.proxyConfig.noProxy.ifBlank { "localhost,127.0.0.1,::1" },
    )
    var isTestingProxy by remember { mutableStateOf(false) }
    var proxyTestResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    LaunchedEffect(showProxySheet) {
        if (showProxySheet) {
            proxyEnabled = settings.proxyConfig.enabled
            proxyHttpState.edit { replace(0, length, settings.proxyConfig.httpProxy) }
            proxyHttpsState.edit { replace(0, length, settings.proxyConfig.httpsProxy) }
            proxySocksState.edit { replace(0, length, settings.proxyConfig.socksProxy) }
            proxyNoProxyState.edit {
                replace(0, length, settings.proxyConfig.noProxy.ifBlank { "localhost,127.0.0.1,::1" })
            }
            proxyTestResult = null
        }
    }

    fun buildProxyDraft(): ProxyConfig {
        val httpVal = proxyHttpState.text.toString().trim()
        val httpsVal = proxyHttpsState.text.toString().trim().ifEmpty { httpVal }
        val socksVal = proxySocksState.text.toString().trim()
        return ProxyConfig(
            enabled = proxyEnabled,
            httpProxy = httpVal,
            httpsProxy = httpsVal,
            socksProxy = socksVal,
            noProxy = proxyNoProxyState.text.toString().trim().ifEmpty { "localhost,127.0.0.1,::1" },
        )
    }

    fun applyProxyPreset(httpUrl: String, httpsUrl: String, socksUrl: String) {
        proxyEnabled = true
        proxyHttpState.edit { replace(0, length, httpUrl) }
        proxyHttpsState.edit { replace(0, length, httpsUrl) }
        proxySocksState.edit { replace(0, length, socksUrl) }
        proxyTestResult = null
    }

    GlassBottomSheet(
        show = showProxySheet,
        backdrop = pageBackdrop,
        title = "网络代理 (Clash / HTTP / SOCKS5)",
        allowDismiss = !isTestingProxy,
        onDismissRequest = { if (!isTestingProxy) showProxySheet = false },
        onDismissFinished = { if (!showProxySheet) keepProxyBackdrop = false },
    ) { innerPadding ->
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
                SwitchPreference(
                    checked = proxyEnabled,
                    onCheckedChange = { proxyEnabled = it },
                    title = "启用网络代理",
                    summary = "保存后同步写入所有容器环境与下载流程",
                )
            }

            SmallTitle(text = "代理客户端一键预设")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val presets = listOf(
                    Triple("Clash 默认 (7890)", "http://127.0.0.1:7890", "socks5h://127.0.0.1:7890"),
                    Triple("Mihomo / Verge (7897)", "http://127.0.0.1:7897", "socks5h://127.0.0.1:7897"),
                    Triple("v2rayNG (10809)", "http://127.0.0.1:10809", "socks5h://127.0.0.1:10808"),
                )
                presets.forEach { (label, httpUrl, socksUrl) ->
                    BasicComponent(
                        title = label,
                        summary = "$httpUrl · $socksUrl",
                        onClick = { applyProxyPreset(httpUrl, httpUrl, socksUrl) },
                    )
                }
            }

            GlassTextField(
                state = proxyHttpState,
                label = "HTTP 代理 (如 http://127.0.0.1:7890)",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            GlassTextField(
                state = proxyHttpsState,
                label = "HTTPS 代理 (留空复用 HTTP 代理)",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            GlassTextField(
                state = proxySocksState,
                label = "SOCKS5 / ALL_PROXY (可选，如 socks5h://127.0.0.1:7890)",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            GlassTextField(
                state = proxyNoProxyState,
                label = "绕过地址 (NO_PROXY)",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = if (isTestingProxy) "正在测试代理连通性..." else "测试代理连通性",
                    summary = proxyTestResult?.second ?: "点击检测当前填写的代理地址",
                    enabled = !isTestingProxy,
                    startAction = {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                        )
                    },
                    onClick = {
                        isTestingProxy = true
                        proxyTestResult = null
                        val draft = buildProxyDraft()
                        scope.launch {
                            val res = containerManager.testProxyConnection(draft)
                            proxyTestResult = res.fold(
                                onSuccess = { msg -> true to msg },
                                onFailure = { err -> false to "连通性测试失败：${err.message ?: "连接异常"}" },
                            )
                            isTestingProxy = false
                        }
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = { showProxySheet = false },
                    enabled = !isTestingProxy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = {
                        val finalConfig = buildProxyDraft()
                        showProxySheet = false
                        scope.launch {
                            settingsRepository.setProxyConfig(finalConfig)
                            containerManager.syncProxyToAllContainers(finalConfig)
                        }
                    },
                    enabled = !isTestingProxy,
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存并同步", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 6. Terminal Font Picker GlassBottomSheet (Online On-Demand Download + Local Font Import)
    val currentAppearance = settings.terminalAppearance
    val downloadedBytes = remember(fontCacheVersion, downloadingFontId, showFontPickerSheet) {
        TerminalFontManager.totalDownloadedFontsBytes(context.filesDir)
    }
    val activeDownloadSpec = downloadingFontId?.let { TerminalFontManager.findSpec(it) }

    GlassBottomSheet(
        show = showFontPickerSheet,
        backdrop = pageBackdrop,
        title = "终端字体",
        allowDismiss = downloadingFontId == null,
        onDismissRequest = {
            if (downloadingFontId == null) showFontPickerSheet = false
        },
        onDismissFinished = { if (!showFontPickerSheet) keepFontPickerBackdrop = false },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activeDownloadSpec != null) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "正在下载：${activeDownloadSpec.displayName}",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                        if (fontDownloadProgress.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { fontDownloadProgress.fraction },
                            )
                        } else {
                            LinearProgressIndicator()
                        }
                        Text(
                            text = fontDownloadProgress.statusText.ifBlank { "准备下载..." },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            fontDownloadError?.let { errMsg ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = errMsg,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }

            TerminalFontCategory.entries.forEach { category ->
                val items = TerminalFontManager.PRESETS.filter { it.category == category }
                if (items.isNotEmpty()) {
                    SmallTitle(text = category.title)
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        items.forEach { spec ->
                            val isSelected = currentAppearance.fontId == spec.id
                            val isLocal = remember(fontCacheVersion, downloadingFontId, spec.id) {
                                TerminalFontManager.isFontAvailableLocally(context.filesDir, spec.id)
                            }
                            val isDownloadingThis = downloadingFontId == spec.id
                            val statusText = when {
                                isDownloadingThis -> "下载中"
                                isSelected -> "使用中"
                                spec.isBuiltIn -> "内置"
                                isLocal -> "已下载"
                                else -> "下载 ${spec.approximateSizeLabel}"
                            }
                            RadioButtonPreference(
                                title = spec.displayName,
                                summary = spec.subtitle,
                                selected = isSelected,
                                enabled = downloadingFontId == null,
                                endActions = {
                                    Text(
                                        text = statusText,
                                        style = MiuixTheme.textStyles.body2,
                                        color = if (isSelected || isDownloadingThis) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantActions
                                        },
                                    )
                                },
                                onClick = {
                                    fontDownloadError = null
                                    if (isLocal) {
                                        scope.launch {
                                            settingsRepository.setTerminalAppearance(
                                                currentAppearance.copy(fontId = spec.id),
                                            )
                                        }
                                        showFontPickerSheet = false
                                        Toast.makeText(
                                            context,
                                            "已切换终端字体：${spec.displayName}",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        downloadingFontId = spec.id
                                        fontDownloadProgress = FontDownloadProgress(
                                            statusText = "正在连接下载 ${spec.displayName}...",
                                        )
                                        fontDownloadJob = scope.launch {
                                            val res = TerminalFontManager.downloadFont(
                                                context = context,
                                                spec = spec,
                                                proxyConfig = settings.proxyConfig,
                                                onProgress = { prog ->
                                                    scope.launch { fontDownloadProgress = prog }
                                                },
                                            )
                                            downloadingFontId = null
                                            fontDownloadJob = null
                                            fontCacheVersion++
                                            res.onSuccess {
                                                settingsRepository.setTerminalAppearance(
                                                    settings.terminalAppearance.copy(fontId = spec.id),
                                                )
                                                showFontPickerSheet = false
                                                Toast.makeText(
                                                    context,
                                                    "已下载并应用：${spec.displayName}",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }.onFailure { err ->
                                                if (err !is CancellationException) {
                                                    fontDownloadError =
                                                        "${spec.displayName} 下载失败：${err.message ?: "请检查网络或代理"}"
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            SmallTitle(text = "本地字体文件")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val isLocalCustomSelected = currentAppearance.fontId == TerminalFontManager.ID_CUSTOM_LOCAL
                ArrowPreference(
                    title = "选择本地字体 (.ttf / .otf / .ttc)",
                    summary = if (isLocalCustomSelected && currentAppearance.customFontName.isNotBlank()) {
                        "当前已导入：${currentAppearance.customFontName}（点击重新选择）"
                    } else {
                        "从手机存储中选取任意 TrueType / OpenType 字体文件"
                    },
                    enabled = downloadingFontId == null,
                    endActions = {
                        Text(
                            text = if (isLocalCustomSelected) "使用中" else "浏览",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    },
                    onClick = {
                        fontDownloadError = null
                        localFontPicker.launch(
                            arrayOf(
                                "font/ttf",
                                "font/otf",
                                "font/collection",
                                "application/x-font-ttf",
                                "application/x-font-otf",
                                "application/octet-stream",
                                "*/*",
                            ),
                        )
                    },
                )
            }

            when {
                downloadingFontId != null -> {
                    GlassDialogButton(
                        onClick = {
                            fontDownloadJob?.cancel()
                            fontDownloadJob = null
                            downloadingFontId = null
                            fontDownloadError = "已取消字体下载"
                        },
                        role = GlassDialogButtonRole.Destructive,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("取消下载", style = MiuixTheme.textStyles.button)
                    }
                }

                downloadedBytes > 0L -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlassDialogButton(
                            onClick = {
                                TerminalFontManager.clearDownloadedFonts(context.filesDir)
                                fontCacheVersion++
                                if (currentAppearance.fontId != TerminalFontManager.ID_BUILTIN_DEFAULT) {
                                    scope.launch {
                                        settingsRepository.setTerminalAppearance(
                                            currentAppearance.copy(
                                                fontId = TerminalFontManager.ID_BUILTIN_DEFAULT,
                                                customFontName = "",
                                            ),
                                        )
                                    }
                                }
                                Toast.makeText(context, "已清理本地字体缓存", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("清理缓存 (${formatBytes(downloadedBytes)})", style = MiuixTheme.textStyles.button)
                        }
                        GlassDialogButton(
                            onClick = { showFontPickerSheet = false },
                            role = GlassDialogButtonRole.Primary,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("关闭", style = MiuixTheme.textStyles.button)
                        }
                    }
                }

                else -> {
                    GlassDialogButton(
                        onClick = { showFontPickerSheet = false },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("关闭", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }
}
