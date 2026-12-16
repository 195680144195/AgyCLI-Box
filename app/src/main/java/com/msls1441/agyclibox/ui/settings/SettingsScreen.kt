package com.msls1441.agyclibox.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.BuildConfig
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AppSettings
import com.msls1441.agyclibox.model.ProxyConfig
import com.msls1441.agyclibox.model.StartupTab
import com.msls1441.agyclibox.model.TerminalColorScheme
import com.msls1441.agyclibox.model.ThemeMode
import com.msls1441.agyclibox.model.UpdateChannel
import com.msls1441.agyclibox.service.ContainerKeepAliveService
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.onboarding.PermissionHelpers
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Global application settings screen.
 * Per-container settings (auto-launch Agent, custom launch args, multi-Agent config files,
 * APT mirror sync, mounts, clone) now live directly inside each container's own settings page.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    containerManager: ContainerManager,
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

    var showProxyDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "设置",
                subtitle = "应用全局配置（容器独立配置请前往容器卡片「设置」）",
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
            // 1. Global Network Proxy
            item { SmallTitle(text = "网络代理") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "全局网络代理 (Clash / HTTP / SOCKS5)",
                        summary = if (settings.proxyConfig.enabled) {
                            val active = listOf(
                                settings.proxyConfig.httpProxy,
                                settings.proxyConfig.httpsProxy,
                                settings.proxyConfig.socksProxy,
                            ).firstOrNull { it.isNotBlank() } ?: "已启用"
                            "已启用：$active（同步至全部容器与下载）"
                        } else {
                            "未启用（直连 / 系统 VPN）"
                        },
                        onClick = { showProxyDialog = true },
                    )
                }
            }

            // 2. Keep-Alive & System Permissions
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
                        summary = "保持 SSH 与 AI 模型请求网络不断连",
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

            // 3. Terminal & Appearance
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

            // 4. Update & About Entry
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
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Refresh,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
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
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Info,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        onClick = onOpenAbout,
                    )
                }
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
}
