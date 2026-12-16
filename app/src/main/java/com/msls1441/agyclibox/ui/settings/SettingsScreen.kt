package com.msls1441.agyclibox.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.onboarding.PermissionHelpers
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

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
    isCheckingUpdate: Boolean = false,
    onCheckUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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

    // Proxy dialog
    var showProxyDialog by remember { mutableStateOf(false) }

    // Terminal font picker & on-demand download dialog
    var showFontPickerDialog by remember { mutableStateOf(false) }
    var downloadingFontId by remember { mutableStateOf<String?>(null) }
    var fontDownloadProgress by remember { mutableStateOf(FontDownloadProgress()) }
    var fontDownloadError by remember { mutableStateOf<String?>(null) }
    var fontDownloadJob by remember { mutableStateOf<Job?>(null) }
    var fontCacheVersion by remember { mutableStateOf(0) }

    val localFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            var displayName = "custom-font.ttf"
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                }
            }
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
                    showFontPickerDialog = false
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
            var displayName = "offline-package.tar.gz"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
                }
            }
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
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "设置",
                subtitle = activeContainer?.let { "当前容器：${it.name}" } ?: "全局配置",
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomOverlayPadding + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1. Container Management (Main Container & Clone)
            item { SmallTitle(text = "容器管理") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    if (containers.isEmpty()) {
                        WindowDropdownPreference(
                            items = listOf("暂无容器"),
                            selectedIndex = 0,
                            title = "当前主容器",
                            summary = "暂无可用容器，请先在「容器」页面创建",
                            enabled = false,
                            onSelectedIndexChange = {},
                        )
                    } else {
                        val activeIdx = containers.indexOfFirst { it.id == activeContainer?.id }.coerceAtLeast(0)
                        val resolvedActive = activeContainer ?: containers[activeIdx]
                        WindowDropdownPreference(
                            items = containers.map { it.name },
                            selectedIndex = activeIdx,
                            title = "当前主容器",
                            summary = "${resolvedActive.name} · ${resolvedActive.installProfile.displayName}",
                            onSelectedIndexChange = { idx ->
                                val chosen = containers.getOrNull(idx) ?: return@WindowDropdownPreference
                                if (chosen.id != activeContainer?.id) {
                                    scope.launch { containerManager.switchContainer(chosen.id) }
                                }
                            },
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
            item { SmallTitle(text = "镜像源与网络代理") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    val mirrors = MirrorSource.entries
                    val currentMirror = activeContainer?.mirrorSource ?: settings.defaultMirrorSource
                    val currentCustomUrl = activeContainer?.customMirrorUrl?.ifBlank { settings.customMirrorUrl }
                        ?: settings.customMirrorUrl
                    WindowDropdownPreference(
                        items = mirrors.map { it.displayName },
                        selectedIndex = mirrors.indexOf(currentMirror).coerceAtLeast(0),
                        title = "Ubuntu APT 镜像源（双向同步）",
                        summary = currentMirror.resolveAptBaseUrl(currentCustomUrl),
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
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = "自定义镜像源地址",
                            summary = currentCustomUrl.ifBlank { "点击配置 Ubuntu Ports URL" },
                            onClick = { showCustomMirrorDialog = true },
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                        onClick = { showProxyDialog = true },
                    )
                }
            }

            // 3. Offline Fallback
            item { SmallTitle(text = "离线组件包兜底") }
            item {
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
            item { SmallTitle(text = "后台保活与系统权限") }
            item {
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "关闭子进程限制指南 (Phantom Process Killer)",
                        summary = "Android 12+ 解除 32 子进程杀进程限制与开发者选项跳转",
                        onClick = { onOpenOnboarding(3) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "重新打开初始引导 (Onboarding)",
                        summary = "重新检查存储权限、HyperOS 自启动、电池策略与容器向导",
                        onClick = { onOpenOnboarding(0) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "小米 HyperOS 自启动与省电策略",
                        summary = "快速跳转系统安全中心设置",
                        onClick = { PermissionHelpers.openMiuiBatteryStrategySettings(context) },
                    )
                }
            }

            // 5. Terminal & Appearance
            item { SmallTitle(text = "终端与外观") }
            item {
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val schemes = TerminalColorScheme.entries
                    WindowDropdownPreference(
                        items = schemes.map { it.displayName },
                        selectedIndex = schemes.indexOf(appearance.colorScheme).coerceAtLeast(0),
                        title = "终端配色方案",
                        onSelectedIndexChange = { idx ->
                            scope.launch {
                                settingsRepository.setTerminalAppearance(
                                    appearance.copy(colorScheme = schemes[idx]),
                                )
                            }
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "终端字体",
                        summary = TerminalFontManager.resolveDisplayName(
                            appearance.fontId,
                            appearance.customFontName,
                        ),
                        onClick = {
                            fontDownloadError = null
                            fontCacheVersion++
                            showFontPickerDialog = true
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val themeModes = ThemeMode.entries
                    val themeLabels = listOf("跟随系统", "浅色模式", "深色模式")
                    WindowDropdownPreference(
                        items = themeLabels,
                        selectedIndex = themeModes.indexOf(settings.themeMode).coerceAtLeast(0),
                        title = "应用主题模式",
                        onSelectedIndexChange = { idx ->
                            scope.launch {
                                settingsRepository.setThemeMode(themeModes[idx])
                            }
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        checked = settings.liquidGlassEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                settingsRepository.setLiquidGlassEnabled(enabled)
                            }
                        },
                        title = "Liquid Glass 液态玻璃底栏",
                        summary = "API 33+ 启用实时背景折射模糊，低版本使用磨砂半透玻璃与高光描边",
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val startupTabs = StartupTab.entries
                    WindowDropdownPreference(
                        items = startupTabs.map { it.displayName },
                        selectedIndex = startupTabs.indexOf(settings.startupTab).coerceAtLeast(0),
                        title = "启动默认页面",
                        onSelectedIndexChange = { idx ->
                            scope.launch {
                                settingsRepository.setStartupTab(startupTabs[idx])
                            }
                        },
                    )
                }
            }

            // 6. Update & About Entry
            item { SmallTitle(text = "更新与关于") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    val channels = UpdateChannel.entries
                    val activeChannel = settings.effectiveUpdateChannel(BuildConfig.VERSION_NAME)
                    WindowDropdownPreference(
                        items = channels.map { it.displayName },
                        selectedIndex = channels.indexOf(activeChannel).coerceAtLeast(0),
                        title = "更新通道",
                        summary = when (activeChannel) {
                            UpdateChannel.STABLE -> "仅接收正式版发布通知"
                            UpdateChannel.BETA -> "接收测试版 (Beta) 与最新正式版通知"
                        },
                        onSelectedIndexChange = { idx ->
                            scope.launch {
                                settingsRepository.setUpdateChannel(channels[idx])
                            }
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = if (isCheckingUpdate) "正在检查更新..." else "检查更新",
                        summary = "当前版本 v${BuildConfig.VERSION_NAME} · ${activeChannel.displayName}通道",
                        onClick = {
                            if (!isCheckingUpdate) {
                                onCheckUpdate()
                            }
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "关于 AgyCLI Box",
                        summary = "v${BuildConfig.VERSION_NAME} · GitHub 仓库与设备信息",
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }

    // Clone Container Configuration Dialog
    if (showCloneDialog) {
        if (installedContainers.isEmpty()) {
            WindowDialog(
                show = true,
                title = "克隆容器",
                summary = "复制选定容器的 rootfs、软件配置与挂载目录生成新容器",
                onDismissRequest = { showCloneDialog = false },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "暂无已安装的容器可克隆，请先在「容器」页面完成至少一个容器的部署。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    DialogActionFooter(
                        negativeText = "取消",
                        positiveText = "开始克隆",
                        positiveEnabled = false,
                        onNegative = { showCloneDialog = false },
                        onPositive = {},
                    )
                }
            }
        } else {
            var sourceIdx by remember(installedContainers) {
                mutableStateOf(
                    installedContainers.indexOfFirst { it.id == activeContainer?.id }.coerceAtLeast(0),
                )
            }
            val safeSourceIdx = sourceIdx.coerceIn(0, installedContainers.lastIndex)
            val sourceContainer = installedContainers[safeSourceIdx]
            val newNameState = rememberTextFieldState("${sourceContainer.name} 副本")
            var activateAfterClone by remember { mutableStateOf(true) }

            WindowDialog(
                show = true,
                title = "克隆容器",
                summary = "复制选定容器的 rootfs、软件配置与挂载目录生成新容器",
                onDismissRequest = { showCloneDialog = false },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        WindowDropdownPreference(
                            items = installedContainers.map { it.name },
                            selectedIndex = safeSourceIdx,
                            title = "源容器",
                            summary = "${sourceContainer.name} · ${sourceContainer.installProfile.displayName}",
                            onSelectedIndexChange = { nextIdx ->
                                val prevDefault = "${sourceContainer.name} 副本"
                                sourceIdx = nextIdx
                                val nextSource = installedContainers[nextIdx]
                                val currentText = newNameState.text.toString()
                                if (currentText.isBlank() || currentText == prevDefault) {
                                    newNameState.edit {
                                        replace(0, length, "${nextSource.name} 副本")
                                    }
                                }
                            },
                        )
                    }
                    TextField(
                        state = newNameState,
                        label = "新容器名称",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "克隆完成后设为当前主容器",
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Switch(
                            checked = activateAfterClone,
                            onCheckedChange = { activateAfterClone = it },
                        )
                    }
                    val trimmedName = newNameState.text.toString().trim()
                    DialogActionFooter(
                        negativeText = "取消",
                        positiveText = "开始克隆",
                        positiveEnabled = trimmedName.isNotEmpty(),
                        onNegative = { showCloneDialog = false },
                        onPositive = {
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
                                containerManager.cloneContainer(
                                    sourceContainerId = targetSourceId,
                                    newName = targetNewName,
                                    activate = targetActivate,
                                ).collect { progress ->
                                    cloneProgress = progress
                                    progress.logLine?.let { cloneLogs += it }
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    // Clone Container Live Progress Dialog
    if (showCloneProgressDialog) {
        val cloneFinished = cloneProgress.phase == SetupPhase.COMPLETED ||
            cloneProgress.phase == SetupPhase.FAILED
        WindowDialog(
            show = true,
            title = when (cloneProgress.phase) {
                SetupPhase.COMPLETED -> "容器克隆完成"
                SetupPhase.FAILED -> "容器克隆失败"
                else -> "正在克隆容器"
            },
            summary = cloneProgress.message.ifBlank { "准备克隆容器..." },
            onDismissRequest = { if (cloneFinished) showCloneProgressDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(
                    progress = { cloneProgress.progressFraction.coerceIn(0f, 1f) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = cloneProgress.phase.name,
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = "${(cloneProgress.progressFraction.coerceIn(0f, 1f) * 100).toInt()}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
                val cloneScrollState = rememberScrollState()
                LaunchedEffect(cloneLogs.size) {
                    if (cloneLogs.isNotEmpty()) {
                        cloneScrollState.animateScrollTo(cloneScrollState.maxValue)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .verticalScroll(cloneScrollState)
                        .padding(10.dp),
                ) {
                    Text(
                        text = cloneLogs.joinToString("\n").ifBlank { "正在初始化克隆任务..." },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 15.sp,
                    )
                }
                cloneProgress.errorMessage?.let { errMsg ->
                    Text(
                        text = errMsg,
                        fontSize = 12.sp,
                        color = AgySemanticColors.errorColor(),
                    )
                }
                Button(
                    onClick = { showCloneProgressDialog = false },
                    enabled = cloneFinished,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (cloneFinished) "完成" else "克隆中...",
                        style = MiuixTheme.textStyles.button,
                    )
                }
            }
        }
    }

    // Mirror Sync Log Dialog
    if (showMirrorSyncDialog) {
        WindowDialog(
            show = true,
            title = mirrorSyncTitle,
            summary = when {
                isSyncingMirror -> "正在同步 /etc/apt/sources.list.d/ubuntu.sources 并执行 apt-get update..."
                mirrorSyncFailed -> "镜像同步失败，请查看下方日志"
                else -> "镜像同步已完成"
            },
            onDismissRequest = { if (!isSyncingMirror) showMirrorSyncDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isSyncingMirror) {
                    LinearProgressIndicator()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .background(
                            color = MiuixTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                ) {
                    Text(
                        text = mirrorSyncLogs.joinToString("\n").ifBlank { "正在写入 APT 配置文件..." },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 15.sp,
                    )
                }
                Button(
                    onClick = { showMirrorSyncDialog = false },
                    enabled = !isSyncingMirror,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isSyncingMirror) "同步中..." else "完成", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // Custom Mirror URL Dialog
    if (showCustomMirrorDialog) {
        val urlState = rememberTextFieldState(
            activeContainer?.customMirrorUrl?.ifBlank { settings.customMirrorUrl } ?: settings.customMirrorUrl,
        )
        WindowDialog(
            show = true,
            title = "自定义 Ubuntu Ports 镜像源",
            summary = "输入如 https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
            onDismissRequest = { showCustomMirrorDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    state = urlState,
                    label = "APT 镜像 URL",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "保存并同步",
                    onNegative = { showCustomMirrorDialog = false },
                    onPositive = {
                        showCustomMirrorDialog = false
                        triggerMirrorSync(MirrorSource.CUSTOM, urlState.text.toString())
                    },
                )
            }
        }
    }

    // Clash / HTTP / SOCKS5 Proxy Configuration Dialog
    if (showProxyDialog) {
        var proxyEnabled by remember { mutableStateOf(settings.proxyConfig.enabled) }
        val httpState = rememberTextFieldState(settings.proxyConfig.httpProxy)
        val httpsState = rememberTextFieldState(settings.proxyConfig.httpsProxy)
        val socksState = rememberTextFieldState(settings.proxyConfig.socksProxy)
        val noProxyState = rememberTextFieldState(
            settings.proxyConfig.noProxy.ifBlank { "localhost,127.0.0.1,::1" },
        )
        var isTestingProxy by remember { mutableStateOf(false) }
        var proxyTestResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

        fun buildDraftConfig(): ProxyConfig {
            val httpVal = httpState.text.toString().trim()
            val httpsVal = httpsState.text.toString().trim().ifEmpty { httpVal }
            val socksVal = socksState.text.toString().trim()
            return ProxyConfig(
                enabled = proxyEnabled,
                httpProxy = httpVal,
                httpsProxy = httpsVal,
                socksProxy = socksVal,
                noProxy = noProxyState.text.toString().trim().ifEmpty { "localhost,127.0.0.1,::1" },
            )
        }

        fun applyPreset(httpUrl: String, httpsUrl: String, socksUrl: String) {
            proxyEnabled = true
            httpState.edit { replace(0, length, httpUrl) }
            httpsState.edit { replace(0, length, httpsUrl) }
            socksState.edit { replace(0, length, socksUrl) }
            proxyTestResult = null
        }

        @OptIn(ExperimentalLayoutApi::class)
        WindowDialog(
            show = true,
            title = "网络代理 (Clash / HTTP / SOCKS5)",
            summary = "支持一键填入 Clash/Mihomo/v2rayNG 端口，保存后同步写入所有容器环境",
            onDismissRequest = { if (!isTestingProxy) showProxyDialog = false },
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("启用代理", fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurface)
                    Switch(checked = proxyEnabled, onCheckedChange = { proxyEnabled = it })
                }

                Text(
                    text = "Clash / 代理客户端快捷预设",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        Triple("Clash 默认 (7890)", "http://127.0.0.1:7890", "socks5h://127.0.0.1:7890"),
                        Triple("Mihomo / Verge (7897)", "http://127.0.0.1:7897", "socks5h://127.0.0.1:7897"),
                        Triple("v2rayNG (10809)", "http://127.0.0.1:10809", "socks5h://127.0.0.1:10808"),
                    ).forEach { (label, httpUrl, socksUrl) ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.13f))
                                .clickable { applyPreset(httpUrl, httpUrl, socksUrl) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                TextField(
                    state = httpState,
                    label = "HTTP 代理 (如 http://127.0.0.1:7890)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    state = httpsState,
                    label = "HTTPS 代理 (留空复用 HTTP 代理)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    state = socksState,
                    label = "SOCKS5 / ALL_PROXY (可选，如 socks5h://127.0.0.1:7890)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    state = noProxyState,
                    label = "绕过地址 (NO_PROXY)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Sleek full-width tonal connectivity test row above the 2-button footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .clickable(enabled = !isTestingProxy) {
                            isTestingProxy = true
                            proxyTestResult = null
                            val draft = buildDraftConfig()
                            scope.launch {
                                val res = containerManager.testProxyConnection(draft)
                                proxyTestResult = res.fold(
                                    onSuccess = { msg -> true to msg },
                                    onFailure = { err -> false to "连通性测试失败：${err.message ?: "连接异常"}" },
                                )
                                isTestingProxy = false
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Refresh,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (isTestingProxy) "正在测试代理连通性..." else "测试代理连通性",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = if (isTestingProxy) "请稍候" else "点击检测",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    proxyTestResult?.let { (ok, message) ->
                        Text(
                            text = message,
                            fontSize = 12.sp,
                            color = if (ok) AgySemanticColors.runningColor() else AgySemanticColors.errorColor(),
                        )
                    }
                }

                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "保存并同步",
                    negativeEnabled = !isTestingProxy,
                    positiveEnabled = !isTestingProxy,
                    onNegative = { showProxyDialog = false },
                    onPositive = {
                        val finalConfig = buildDraftConfig()
                        showProxyDialog = false
                        scope.launch {
                            settingsRepository.setProxyConfig(finalConfig)
                            containerManager.syncProxyToAllContainers(finalConfig)
                        }
                    },
                )
            }
        }
    }

    // Terminal Font Picker Dialog (Online On-Demand Download + Local Font Import)
    if (showFontPickerDialog) {
        val currentAppearance = settings.terminalAppearance
        val downloadedBytes = remember(fontCacheVersion, downloadingFontId) {
            TerminalFontManager.totalDownloadedFontsBytes(context.filesDir)
        }
        val activeDownloadSpec = downloadingFontId?.let { TerminalFontManager.findSpec(it) }

        WindowDialog(
            show = true,
            title = "终端字体",
            summary = "预置开源与手机厂商字体均不内置，点选即在线下载并即时生效；亦支持导入本地字体",
            onDismissRequest = {
                if (downloadingFontId == null) showFontPickerDialog = false
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (activeDownloadSpec != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "正在下载：${activeDownloadSpec.displayName}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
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
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }

                fontDownloadError?.let { errMsg ->
                    Text(
                        text = errMsg,
                        fontSize = 12.sp,
                        color = AgySemanticColors.errorColor(),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 370.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TerminalFontCategory.entries.forEach { category ->
                        val items = TerminalFontManager.PRESETS.filter { it.category == category }
                        if (items.isNotEmpty()) {
                            Text(
                                text = category.title,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                            )
                            items.forEach { spec ->
                                val isSelected = currentAppearance.fontId == spec.id
                                val isLocal = remember(fontCacheVersion, downloadingFontId, spec.id) {
                                    TerminalFontManager.isFontAvailableLocally(context.filesDir, spec.id)
                                }
                                val isDownloadingThis = downloadingFontId == spec.id

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) {
                                                MiuixTheme.colorScheme.primary.copy(alpha = 0.13f)
                                            } else {
                                                MiuixTheme.colorScheme.surface
                                            },
                                        )
                                        .clickable(enabled = downloadingFontId == null) {
                                            fontDownloadError = null
                                            if (isLocal) {
                                                scope.launch {
                                                    settingsRepository.setTerminalAppearance(
                                                        currentAppearance.copy(fontId = spec.id),
                                                    )
                                                }
                                                showFontPickerDialog = false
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
                                                        showFontPickerDialog = false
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
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = spec.displayName,
                                            fontSize = 14.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MiuixTheme.colorScheme.primary
                                            } else {
                                                MiuixTheme.colorScheme.onSurface
                                            },
                                        )
                                        Text(
                                            text = spec.subtitle,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val badgeLabel = when {
                                        isDownloadingThis -> "下载中"
                                        isSelected -> "使用中"
                                        spec.isBuiltIn -> "内置"
                                        isLocal -> "已下载"
                                        else -> "下载 ${spec.approximateSizeLabel}"
                                    }
                                    val badgeBg = when {
                                        isSelected || isDownloadingThis -> MiuixTheme.colorScheme.primary
                                        isLocal || spec.isBuiltIn -> MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                        else -> MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    }
                                    val badgeFg = when {
                                        isSelected || isDownloadingThis -> MiuixTheme.colorScheme.onPrimary
                                        isLocal || spec.isBuiltIn -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        else -> MiuixTheme.colorScheme.primary
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(badgeBg)
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = badgeFg,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Local Font Picker Entry
                    Text(
                        text = "本地字体文件",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                    )
                    val isLocalCustomSelected = currentAppearance.fontId == TerminalFontManager.ID_CUSTOM_LOCAL
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isLocalCustomSelected) {
                                    MiuixTheme.colorScheme.primary.copy(alpha = 0.13f)
                                } else {
                                    MiuixTheme.colorScheme.surface
                                },
                            )
                            .clickable(enabled = downloadingFontId == null) {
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
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "选择本地字体 (.ttf / .otf / .ttc)",
                                fontSize = 14.sp,
                                fontWeight = if (isLocalCustomSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isLocalCustomSelected) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                text = if (isLocalCustomSelected && currentAppearance.customFontName.isNotBlank()) {
                                    "当前已导入：${currentAppearance.customFontName}（点击重新选择）"
                                } else {
                                    "从手机存储中选取任意 TrueType / OpenType 字体文件"
                                },
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isLocalCustomSelected) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    },
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (isLocalCustomSelected) "使用中" else "浏览文件",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isLocalCustomSelected) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    MiuixTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                }

                when {
                    downloadingFontId != null -> {
                        Button(
                            onClick = {
                                fontDownloadJob?.cancel()
                                fontDownloadJob = null
                                downloadingFontId = null
                                fontDownloadError = "已取消字体下载"
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("取消下载", style = MiuixTheme.textStyles.button)
                        }
                    }

                    downloadedBytes > 0L -> {
                        DialogActionFooter(
                            negativeText = "清理已下 (${formatBytes(downloadedBytes)})",
                            positiveText = "关闭",
                            onNegative = {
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
                            onPositive = { showFontPickerDialog = false },
                        )
                    }

                    else -> {
                        Button(
                            onClick = { showFontPickerDialog = false },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("关闭", style = MiuixTheme.textStyles.button)
                        }
                    }
                }
            }
        }
    }
}
