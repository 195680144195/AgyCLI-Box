package com.msls1441.agyclibox.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.AppSettings
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.SetupPhase
import com.msls1441.agyclibox.model.SetupProgress
import com.msls1441.agyclibox.ui.components.ContainerSetupForm
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.components.querySafDocumentMeta
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Desktop
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun OnboardingScreen(
    settings: AppSettings,
    containerRepository: ContainerRepository,
    settingsRepository: SettingsRepository,
    containerManager: ContainerManager,
    initialStep: Int = 0,
    onCompleted: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val contentBackdrop = rememberGlassBackdrop()
    var step by remember(initialStep) { mutableIntStateOf(initialStep.coerceIn(0, 4)) }
    var hasStorage by remember { mutableStateOf(PermissionHelpers.hasStoragePermission(context)) }
    var hasNotification by remember { mutableStateOf(PermissionHelpers.hasNotificationPermission(context)) }
    var ignoringBattery by remember { mutableStateOf(PermissionHelpers.isIgnoringBatteryOptimizations(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasStorage = PermissionHelpers.hasStoragePermission(context)
                hasNotification = PermissionHelpers.hasNotificationPermission(context)
                ignoringBattery = PermissionHelpers.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var isSetupRunning by remember { mutableStateOf(false) }

    val stepTitles = listOf(
        "欢迎使用",
        "存储访问权限",
        "后台保活策略",
        "关闭子进程限制",
        "初始化容器",
    )

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = stepTitles[step],
                subtitle = "步骤 ${step + 1} / ${stepTitles.size}",
                expandable = false,
                backdrop = contentBackdrop,
                progressiveBlur = contentBackdrop != null,
                bottomContent = {
                    LinearProgressIndicator(
                        progress = { (step + 1f) / stepTitles.size.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    TextButton(
                        text = "上一步",
                        enabled = !isSetupRunning,
                        onClick = { step = (step - 1).coerceAtLeast(0) },
                    )
                } else {
                    TextButton(
                        text = "跳过引导",
                        enabled = !isSetupRunning,
                        onClick = {
                            scope.launch {
                                containerRepository.ensureDefaultContainer()
                                settingsRepository.setOnboardingCompleted(true)
                                onCompleted()
                            }
                        },
                    )
                }

                if (step < 4) {
                    Button(
                        onClick = { step = (step + 1).coerceAtMost(4) },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(
                            text = if (step == 0) "开始配置" else "下一步",
                            style = MiuixTheme.textStyles.button,
                        )
                    }
                } else {
                    TextButton(
                        text = "稍后配置，直接进入",
                        enabled = !isSetupRunning,
                        onClick = {
                            scope.launch {
                                containerRepository.ensureDefaultContainer()
                                settingsRepository.setOnboardingCompleted(true)
                                onCompleted()
                            }
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val pagePadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = maxOf(innerPadding.calculateBottomPadding(), navBottom) + 16.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop) else Modifier),
        ) {
            AnimatedContent(
                targetState = step,
                label = "onboardingStepTransition",
            ) { currentStep ->
                when (currentStep) {
                    0 -> WelcomeStep(contentPadding = pagePadding)
                    1 -> StoragePermissionStep(
                        hasStorage = hasStorage,
                        onRefresh = {
                            hasStorage = PermissionHelpers.hasStoragePermission(context)
                        },
                        contentPadding = pagePadding,
                    )
                    2 -> KeepAlivePermissionStep(
                        hasNotification = hasNotification,
                        ignoringBattery = ignoringBattery,
                        onNotificationResult = { granted ->
                            hasNotification = granted || PermissionHelpers.hasNotificationPermission(context)
                        },
                        contentPadding = pagePadding,
                    )
                    3 -> PhantomProcessKillerStep(
                        acknowledged = settings.phantomProcessGuideAcked,
                        onAcknowledgeChange = { ack ->
                            scope.launch {
                                settingsRepository.setPhantomProcessGuideAcked(ack)
                            }
                        },
                        contentPadding = pagePadding,
                    )
                    else -> InitialContainerSetupStep(
                        settings = settings,
                        containerRepository = containerRepository,
                        settingsRepository = settingsRepository,
                        containerManager = containerManager,
                        backdrop = contentBackdrop,
                        contentPadding = pagePadding,
                        onRunningChange = { isSetupRunning = it },
                        onFinish = {
                            scope.launch {
                                settingsRepository.setOnboardingCompleted(true)
                                onCompleted()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep(
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(vertical = 24.dp, horizontal = 16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Desktop),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
                Text(
                    text = "AgyCLI Box",
                    style = MiuixTheme.textStyles.title2,
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                )
                Text(
                    text = "Ubuntu 24.04 arm64 · 多 AI CLI Agent 容器平台",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "Author: Gemini&msls1441",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }

        SmallTitle(text = "核心特性")

        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = "多容器隔离运行",
                summary = "基于 PRoot 的独立 Ubuntu 24.04 LTS arm64 根文件系统，支持精简/普通环境预设与多标签终端。",
                startAction = {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Layers),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 12.dp).size(24.dp),
                    )
                },
            )
            BasicComponent(
                title = "多共享目录双向互通",
                summary = "默认映射 /storage/emulated/0/Download/agycli 到容器 /root/agycli，支持自定义多个目录挂载。",
                startAction = {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Folder),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 12.dp).size(24.dp),
                    )
                },
            )
            BasicComponent(
                title = "国内镜像加速与离线兜底",
                summary = "支持清华 TUNA、中科大、阿里云、华为云双向 APT 同步，网络受限时可导入离线组件包。",
                startAction = {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 12.dp).size(24.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun StoragePermissionStep(
    hasStorage: Boolean,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        onRefresh()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = "存储权限与共享目录",
                summary = "PRoot 容器需要所有文件访问权限，才能将手机中的 Download/agycli 以及自定义目录实时挂载进 /root/agycli 进行代码读写。",
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "所有文件访问权限 (MANAGE_EXTERNAL_STORAGE)",
                summary = "挂载 /storage/emulated/0/Download/agycli 与自定义共享目录所需",
                endActions = {
                    Text(
                        text = if (hasStorage) "已授权" else "未授权",
                        style = MiuixTheme.textStyles.body2,
                        color = if (hasStorage) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.error
                        },
                    )
                },
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        PermissionHelpers.openAllFilesAccessSettings(context)
                    } else {
                        legacyPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            ),
                        )
                    }
                },
            )
        }

        SmallTitle(text = "默认共享路径映射")
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = "宿主机路径",
                summary = "/storage/emulated/0/Download/agycli",
            )
            BasicComponent(
                title = "容器内路径",
                summary = "/root/agycli",
            )
        }
    }
}

@Composable
private fun KeepAlivePermissionStep(
    hasNotification: Boolean,
    ignoringBattery: Boolean,
    onNotificationResult: (Boolean) -> Unit,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onNotificationResult(granted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = "后台保活与省电策略",
                summary = "防止在后台运行 agy CLI 或安装依赖时被 HyperOS / Android 系统强杀，建议授予通知、电池白名单与自启动权限。",
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "通知权限 (POST_NOTIFICATIONS)",
                summary = "展示前台保活服务状态与一键停止入口",
                endActions = {
                    Text(
                        text = if (hasNotification) "已开启" else "点击授权",
                        style = MiuixTheme.textStyles.body2,
                        color = if (hasNotification) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantActions
                        },
                    )
                },
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onNotificationResult(true)
                    }
                },
            )
            ArrowPreference(
                title = "忽略电池优化 (白名单)",
                summary = "允许 PRoot 与终端会话在熄屏或切后台后继续运行",
                endActions = {
                    Text(
                        text = if (ignoringBattery) "已加入" else "去设置",
                        style = MiuixTheme.textStyles.body2,
                        color = if (ignoringBattery) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantActions
                        },
                    )
                },
                onClick = { PermissionHelpers.requestIgnoreBatteryOptimizations(context) },
            )
        }

        SmallTitle(text = "小米 HyperOS / MIUI 专项快捷入口")
        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "开启自启动权限 (AutoStart)",
                summary = "跳转系统自启动管理页，允许 AgyCLI Box 后台拉起守护进程",
                onClick = { PermissionHelpers.openMiuiAutoStartSettings(context) },
            )
            ArrowPreference(
                title = "省电策略设为「无限制」",
                summary = "打开系统应用省电配置，避免切后台数分钟后被冻结",
                onClick = { PermissionHelpers.openMiuiBatteryStrategySettings(context) },
            )
        }
    }
}

@Composable
private fun PhantomProcessKillerStep(
    acknowledged: Boolean,
    onAcknowledgeChange: (Boolean) -> Unit,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val needsGuide = PermissionHelpers.isPhantomProcessRestrictionPossible()
    var copiedMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = "Android ${Build.VERSION.RELEASE} 子进程限制说明",
                summary = "Android 12+ 的 Phantom Process Killer 会在应用子进程超过 32 个或后台占用较高时直接发送 Signal 9 杀掉 PRoot/agy 进程（表现为终端突然退出 [Process completed (signal 9)]）。",
                endActions = {
                    Text(
                        text = if (needsGuide) "需要处理" else "无需处理",
                        style = MiuixTheme.textStyles.body2,
                        color = if (needsGuide) {
                            MiuixTheme.colorScheme.error
                        } else {
                            MiuixTheme.colorScheme.primary
                        },
                    )
                },
            )
        }

        SmallTitle(text = "解除方法")
        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "方法一：开发者选项开关（推荐）",
                summary = "进入系统「开发者选项」-> 找到并开启「停用子进程限制」(Disable child process restrictions)",
                onClick = { PermissionHelpers.openDeveloperOptions(context) },
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "方法二：ADB / Shizuku 命令行解除",
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                )
                Text(
                    text = PermissionHelpers.PHANTOM_DISABLE_ADB_CMD,
                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            PermissionHelpers.copyToClipboard(
                                context,
                                "ADB Phantom Disable",
                                PermissionHelpers.PHANTOM_DISABLE_ADB_CMD,
                            )
                            copiedMessage = "已复制 ADB 命令"
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("复制 ADB", style = MiuixTheme.textStyles.button)
                    }
                    TextButton(
                        text = "复制 Shizuku/Root",
                        onClick = {
                            PermissionHelpers.copyToClipboard(
                                context,
                                "Root Phantom Disable",
                                PermissionHelpers.PHANTOM_DISABLE_SHIZUKU_CMD,
                            )
                            copiedMessage = "已复制 Root/Shizuku 命令"
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                copiedMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchPreference(
                checked = acknowledged,
                onCheckedChange = onAcknowledgeChange,
                title = "我已了解并完成子进程限制设置",
                summary = "可随时在「设置 -> 后台保活与系统权限」中重新查看此指南",
            )
        }
    }
}

@Composable
private fun InitialContainerSetupStep(
    settings: AppSettings,
    containerRepository: ContainerRepository,
    settingsRepository: SettingsRepository,
    containerManager: ContainerManager,
    backdrop: Backdrop?,
    contentPadding: PaddingValues,
    onRunningChange: (Boolean) -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val nameState = rememberTextFieldState("Ubuntu 24.04 (默认)")
    val customUrlState = rememberTextFieldState(settings.customMirrorUrl)
    var selectedMirror by remember { mutableStateOf(settings.defaultMirrorSource) }
    var selectedProfile by remember { mutableStateOf(settings.defaultInstallProfile) }
    var selectedAgents by remember { mutableStateOf(AgentRegistry.defaultSelection()) }
    var useOfflinePackage by remember { mutableStateOf(false) }
    var selectedOfflineSpec by remember { mutableStateOf(settings.lastOfflinePackage) }
    val cachedRootfs = remember { containerManager.getCachedRootfsInfo() }

    var isRunning by remember { mutableStateOf(false) }
    var progressState by remember { mutableStateOf(SetupProgress()) }
    var logsExpanded by remember { mutableStateOf(false) }
    val setupLogs = remember { mutableStateListOf<String>() }

    val offlineFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val (displayName, sizeBytes) = querySafDocumentMeta(context, uri, "offline-rootfs.tar.gz")
            selectedOfflineSpec = OfflinePackageSpec(
                sourceUriOrPath = uri.toString(),
                sourceType = OfflinePackageSourceType.SAF_URI,
                displayName = displayName,
                sizeBytes = sizeBytes,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ContainerSetupForm(
            nameState = nameState,
            customMirrorState = customUrlState,
            selectedProfile = selectedProfile,
            onSelectProfile = { selectedProfile = it },
            selectedAgents = selectedAgents,
            onSelectedAgentsChange = { selectedAgents = it },
            selectedMirror = selectedMirror,
            onSelectMirror = { selectedMirror = it },
            cachedRootfs = cachedRootfs,
            enabled = !isRunning,
            backdrop = backdrop,
            showOfflineOption = true,
            useOfflinePackage = useOfflinePackage,
            onUseOfflineChange = { useOfflinePackage = it },
            selectedOfflineSpec = selectedOfflineSpec,
            onPickOfflinePackage = {
                offlineFilePicker.launch(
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

        // Progress & expandable log output
        if (progressState.phase != SetupPhase.IDLE || setupLogs.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = progressState.message.ifBlank { "准备中..." },
                            style = MiuixTheme.textStyles.body1,
                            color = if (progressState.phase == SetupPhase.FAILED) {
                                MiuixTheme.colorScheme.error
                            } else {
                                MiuixTheme.colorScheme.onSurfaceContainer
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${(progressState.progressFraction * 100).toInt()}%",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progressState.progressFraction.coerceIn(0f, 1f) },
                    )
                    if (progressState.totalBytes > 0L) {
                        Text(
                            text = "${formatBytes(progressState.bytesDownloaded)} / ${formatBytes(progressState.totalBytes)}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                SwitchPreference(
                    checked = logsExpanded,
                    onCheckedChange = { logsExpanded = it },
                    title = "展开详细日志",
                    summary = "共 ${setupLogs.size} 行输出",
                )
                if (logsExpanded) {
                    Text(
                        text = setupLogs.joinToString("\n").ifBlank { "等待日志输出..." },
                        style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                    )
                }
            }
        }

        val readyToFinish = progressState.phase == SetupPhase.COMPLETED
        Button(
            onClick = {
                if (readyToFinish) {
                    onFinish()
                } else {
                    val offlineSpec = selectedOfflineSpec
                    if (useOfflinePackage && offlineSpec == null) {
                        val msg = "请先选择离线组件包文件"
                        setupLogs += "[Error] $msg"
                        logsExpanded = true
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    isRunning = true
                    onRunningChange(true)
                    setupLogs.clear()
                    scope.launch {
                        try {
                            settingsRepository.setDefaultInstallProfile(selectedProfile)
                            settingsRepository.setDefaultMirrorSource(selectedMirror, customUrlState.text.toString())
                            val existing = containerRepository.ensureDefaultContainer()
                            val updated = existing.copy(
                                name = nameState.text.toString().trim().ifEmpty { existing.name },
                                installProfile = selectedProfile,
                                selectedAgents = AgentRegistry.normalizeIds(selectedAgents),
                                mirrorSource = selectedMirror,
                                customMirrorUrl = customUrlState.text.toString().trim(),
                            )
                            containerRepository.upsertContainer(updated)
                            val flow = if (useOfflinePackage && offlineSpec != null) {
                                containerManager.importOfflinePackage(
                                    containerId = updated.id,
                                    spec = offlineSpec,
                                    profileOverride = selectedProfile,
                                    selectedAgentsOverride = selectedAgents,
                                )
                            } else {
                                containerManager.setupContainerOnline(
                                    containerId = updated.id,
                                    profileOverride = selectedProfile,
                                    selectedAgentsOverride = selectedAgents,
                                )
                            }
                            flow.collect { progress ->
                                progressState = progress
                                progress.logLine?.let { line ->
                                    setupLogs += line
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            val err = t.message ?: t.javaClass.simpleName
                            progressState = progressState.copy(phase = SetupPhase.FAILED, message = err)
                            setupLogs += "[Error] $err"
                        } finally {
                            isRunning = false
                            onRunningChange(false)
                        }
                    }
                }
            },
            enabled = !isRunning,
            colors = ButtonDefaults.buttonColorsPrimary(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = when {
                    readyToFinish -> "部署完成，进入 AgyCLI Box"
                    isRunning -> "正在部署 Ubuntu 容器..."
                    useOfflinePackage -> "开始导入离线包并部署"
                    cachedRootfs != null -> "复用本地缓存快速部署容器"
                    else -> "开始在线下载并安装容器"
                },
                style = MiuixTheme.textStyles.button,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}
