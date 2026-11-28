package com.msls1441.agyclibox.ui.onboarding

import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AppSettings
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.SetupPhase
import com.msls1441.agyclibox.model.SetupProgress
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.components.TerminalTabIcon
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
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

    val stepTitles = listOf(
        "欢迎使用",
        "存储访问权限",
        "后台保活策略",
        "关闭子进程限制",
        "初始化容器",
    )

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            // HyperOS-styled top step indicator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "步骤 ${step + 1} / ${stepTitles.size}",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stepTitles[step],
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(stepTitles.size) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx <= step) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.dividerLine
                                    },
                                ),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = step,
                    label = "onboardingStepTransition",
                ) { currentStep ->
                    when (currentStep) {
                        0 -> WelcomeStep()
                        1 -> StoragePermissionStep(
                            hasStorage = hasStorage,
                            onRefresh = {
                                hasStorage = PermissionHelpers.hasStoragePermission(context)
                            },
                        )
                        2 -> KeepAlivePermissionStep(
                            hasNotification = hasNotification,
                            ignoringBattery = ignoringBattery,
                            onNotificationResult = { granted ->
                                hasNotification = granted || PermissionHelpers.hasNotificationPermission(context)
                            },
                        )
                        3 -> PhantomProcessKillerStep(
                            acknowledged = settings.phantomProcessGuideAcked,
                            onAcknowledgeChange = { ack ->
                                scope.launch {
                                    settingsRepository.setPhantomProcessGuideAcked(ack)
                                }
                            },
                        )
                        else -> InitialContainerSetupStep(
                            settings = settings,
                            containerRepository = containerRepository,
                            settingsRepository = settingsRepository,
                            containerManager = containerManager,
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

            // Bottom wizard controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    TextButton(
                        text = "上一步",
                        onClick = { step = (step - 1).coerceAtLeast(0) },
                    )
                } else {
                    TextButton(
                        text = "跳过引导",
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
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(22.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MiuixTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TerminalTabIcon,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "AgyCLI Box",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Ubuntu 24.04 arm64 · Google Antigravity CLI",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = "Author: Gemini&msls1441",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }

        SmallTitle(text = "核心特性", insideMargin = PaddingValues(horizontal = 8.dp, vertical = 2.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            FeatureItemRow(
                icon = MiuixIcons.Layers,
                title = "多容器隔离运行",
                summary = "基于 PRoot 的独立 Ubuntu 24.04 LTS arm64 根文件系统，支持精简/完整环境预设与多标签终端。",
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            FeatureItemRow(
                icon = MiuixIcons.Folder,
                title = "多共享目录双向互通",
                summary = "默认映射 /storage/emulated/0/Download/agycli 到容器 /root/agycli，支持自定义多个目录挂载。",
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            FeatureItemRow(
                icon = MiuixIcons.Download,
                title = "国内镜像加速与离线兜底",
                summary = "支持清华 TUNA、中科大、阿里云、华为云双向 APT 同步，网络受限时可导入离线组件包。",
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun FeatureItemRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    summary: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = summary,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun StoragePermissionStep(
    hasStorage: Boolean,
    onRefresh: () -> Unit,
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
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "存储权限与共享目录",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Text(
            text = "PRoot 容器需要所有文件访问权限，才能将手机中的 Download/agycli 以及自定义目录实时挂载进 /root/agycli 进行代码读写。",
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            lineHeight = 20.sp,
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "所有文件访问权限 (MANAGE_EXTERNAL_STORAGE)",
                summary = "挂载 /storage/emulated/0/Download/agycli 与自定义共享目录所需",
                endActions = {
                    StatusPill(
                        text = if (hasStorage) "已授权" else "未授权",
                        color = if (hasStorage) AgySemanticColors.runningColor() else AgySemanticColors.warningColor(),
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

        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text(
                text = "默认共享路径映射",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "宿主机：/storage/emulated/0/Download/agycli\n容器内：/root/agycli",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun KeepAlivePermissionStep(
    hasNotification: Boolean,
    ignoringBattery: Boolean,
    onNotificationResult: (Boolean) -> Unit,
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
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "后台保活与省电策略",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Text(
            text = "防止在后台运行 agy CLI 或安装依赖时被 HyperOS / Android 系统强杀，建议授予通知、电池白名单与自启动权限。",
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            lineHeight = 20.sp,
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "通知权限 (POST_NOTIFICATIONS)",
                summary = "展示前台保活服务状态与一键停止入口",
                endActions = {
                    StatusPill(
                        text = if (hasNotification) "已开启" else "点击授权",
                        color = if (hasNotification) AgySemanticColors.runningColor() else AgySemanticColors.warningColor(),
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
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ArrowPreference(
                title = "忽略电池优化 (白名单)",
                summary = "允许 PRoot 与终端会话在熄屏或切后台后继续运行",
                endActions = {
                    StatusPill(
                        text = if (ignoringBattery) "已加入" else "去设置",
                        color = if (ignoringBattery) AgySemanticColors.runningColor() else AgySemanticColors.warningColor(),
                    )
                },
                onClick = { PermissionHelpers.requestIgnoreBatteryOptimizations(context) },
            )
        }

        SmallTitle(text = "小米 HyperOS / MIUI 专项快捷入口", insideMargin = PaddingValues(horizontal = 8.dp, vertical = 2.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "开启自启动权限 (AutoStart)",
                summary = "跳转系统自启动管理页，允许 AgyCLI Box 后台拉起守护进程",
                onClick = { PermissionHelpers.openMiuiAutoStartSettings(context) },
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
) {
    val context = LocalContext.current
    val needsGuide = PermissionHelpers.isPhantomProcessRestrictionPossible()
    var copiedMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "关闭子进程限制",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            StatusPill(
                text = if (needsGuide) "Android ${Build.VERSION.RELEASE} 需要处理" else "当前系统无需处理",
                color = if (needsGuide) AgySemanticColors.warningColor() else AgySemanticColors.runningColor(),
            )
        }

        Text(
            text = "Android 12+ 的 Phantom Process Killer 会在应用子进程超过 32 个或后台占用较高时直接发送 Signal 9 杀掉 PRoot/agy 进程（表现为终端突然退出 [Process completed (signal 9)]）。",
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            lineHeight = 20.sp,
        )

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
            Text(
                text = "方法二：ADB / Shizuku 命令行解除",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surface)
                    .padding(12.dp),
            ) {
                Text(
                    text = PermissionHelpers.PHANTOM_DISABLE_ADB_CMD,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MiuixTheme.colorScheme.onSurface,
                    lineHeight = 16.sp,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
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
                ) {
                    Icon(
                        imageVector = MiuixIcons.Copy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("复制 ADB 命令", style = MiuixTheme.textStyles.button)
                }
                TextButton(
                    text = "复制 Root/Shizuku 命令",
                    onClick = {
                        PermissionHelpers.copyToClipboard(
                            context,
                            "Root Phantom Disable",
                            PermissionHelpers.PHANTOM_DISABLE_SHIZUKU_CMD,
                        )
                        copiedMessage = "已复制 Root/Shizuku 命令"
                    },
                )
            }
            copiedMessage?.let { msg ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    color = AgySemanticColors.runningColor(),
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchPreference(
                checked = acknowledged,
                onCheckedChange = onAcknowledgeChange,
                title = "我已了解并完成子进程限制设置",
                summary = "可随时在「设置 -> 后台保活与权限」中重新查看此指南",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InitialContainerSetupStep(
    settings: AppSettings,
    containerRepository: ContainerRepository,
    settingsRepository: SettingsRepository,
    containerManager: ContainerManager,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val nameState = rememberTextFieldState("Ubuntu 24.04 (默认)")
    val customUrlState = rememberTextFieldState(settings.customMirrorUrl)
    var selectedMirror by remember { mutableStateOf(settings.defaultMirrorSource) }
    var selectedProfile by remember { mutableStateOf(settings.defaultInstallProfile) }
    var useOfflinePackage by remember { mutableStateOf(false) }
    var selectedOfflineSpec by remember { mutableStateOf(settings.lastOfflinePackage) }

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
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            var displayName = "offline-rootfs.tar.gz"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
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
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "初始容器部署向导",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.onSurface,
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text(
                text = "容器名称",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            TextField(
                state = nameState,
                label = "例如：Ubuntu 24.04 (默认)",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                enabled = !isRunning,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            val mirrors = MirrorSource.entries
            WindowDropdownPreference(
                items = mirrors.map { it.displayName },
                selectedIndex = mirrors.indexOf(selectedMirror).coerceAtLeast(0),
                title = "APT 与 Rootfs 镜像源",
                summary = selectedMirror.resolveAptBaseUrl(customUrlState.text.toString()),
                enabled = !isRunning,
                onSelectedIndexChange = { idx ->
                    selectedMirror = mirrors[idx]
                },
            )
            if (selectedMirror == MirrorSource.CUSTOM) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    TextField(
                        state = customUrlState,
                        label = "输入自定义 Ubuntu Ports 镜像 URL",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        enabled = !isRunning,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        SmallTitle(text = "预装环境包方案", insideMargin = PaddingValues(horizontal = 8.dp, vertical = 2.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InstallProfile.entries.forEach { profile ->
                val isSelected = selectedProfile == profile
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSelected) 1.5.dp else 0.dp,
                            color = if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(16.dp),
                        ),
                    insideMargin = PaddingValues(14.dp),
                    onClick = if (!isRunning) {
                        { selectedProfile = profile }
                    } else {
                        null
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = profile.displayName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                        )
                        StatusPill(
                            text = if (isSelected) "已选择" else "点击选择",
                            color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = profile.subtitle,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.defaultPackages.take(8).forEach { pkg ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MiuixTheme.colorScheme.surface)
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = pkg,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        if (profile.defaultPackages.size > 8) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "+${profile.defaultPackages.size - 8} 项",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchPreference(
                checked = useOfflinePackage,
                onCheckedChange = { useOfflinePackage = it },
                title = "使用离线组件包安装",
                summary = "默认使用在线高速下载；若当前无网络或镜像受限可导入本地 .tar.gz / .tar.xz / .zip 组件包",
                enabled = !isRunning,
            )
            if (useOfflinePackage) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ArrowPreference(
                    title = "选择离线组件包 (SAF)",
                    summary = selectedOfflineSpec?.let {
                        "${it.displayName} (${formatBytes(it.sizeBytes)})"
                    } ?: "点击选择 Ubuntu arm64 rootfs 或完整离线包",
                    enabled = !isRunning,
                    onClick = {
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
            }
        }

        // Progress & expandable log output
        if (progressState.phase != SetupPhase.IDLE || setupLogs.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = progressState.message.ifBlank { "准备中..." },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (progressState.phase == SetupPhase.FAILED) {
                            AgySemanticColors.errorColor()
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(progressState.progressFraction * 100).toInt()}%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progressState.progressFraction.coerceIn(0f, 1f) },
                )
                if (progressState.totalBytes > 0L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${formatBytes(progressState.bytesDownloaded)} / ${formatBytes(progressState.totalBytes)}",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (logsExpanded) "收起详细日志 ▲" else "展开详细日志 (${setupLogs.size} 行) ▼",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.clickable { logsExpanded = !logsExpanded },
                )
                AnimatedVisibility(visible = logsExpanded) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    ) {
                        Text(
                            text = setupLogs.joinToString("\n").ifBlank { "等待日志输出..." },
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            lineHeight = 15.sp,
                        )
                    }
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
                        setupLogs += "[Error] 请先选择离线组件包文件"
                        return@Button
                    }
                    isRunning = true
                    setupLogs.clear()
                    scope.launch {
                        settingsRepository.setDefaultInstallProfile(selectedProfile)
                        settingsRepository.setDefaultMirrorSource(selectedMirror, customUrlState.text.toString())
                        val existing = containerRepository.ensureDefaultContainer()
                        val updated = existing.copy(
                            name = nameState.text.toString().trim().ifEmpty { existing.name },
                            installProfile = selectedProfile,
                            mirrorSource = selectedMirror,
                            customMirrorUrl = customUrlState.text.toString().trim(),
                        )
                        containerRepository.upsertContainer(updated)
                        val flow = if (useOfflinePackage && offlineSpec != null) {
                            containerManager.importOfflinePackage(
                                containerId = updated.id,
                                spec = offlineSpec,
                                profileOverride = selectedProfile,
                            )
                        } else {
                            containerManager.setupContainerOnline(
                                containerId = updated.id,
                                profileOverride = selectedProfile,
                            )
                        }
                        flow.collect { progress ->
                            progressState = progress
                            progress.logLine?.let { line ->
                                setupLogs += line
                            }
                            if (progress.phase == SetupPhase.COMPLETED || progress.phase == SetupPhase.FAILED) {
                                isRunning = false
                            }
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
                    else -> "开始在线下载并安装容器"
                },
                style = MiuixTheme.textStyles.button,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
