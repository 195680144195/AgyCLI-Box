package com.msls1441.agyclibox.ui.about

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.system.Os
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.BuildConfig
import com.msls1441.agyclibox.engine.AppUpdateChecker
import com.msls1441.agyclibox.model.UpdateChannel
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Desktop
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * Pure Miuix HyperOS 4 About page with device diagnostics, links, and update trigger.
 * Author: Gemini&msls1441
 */
@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    currentChannel: UpdateChannel = UpdateChannel.STABLE,
    isCheckingUpdate: Boolean = false,
    onCheckUpdate: () -> Unit = {},
    onOpenUrl: ((String) -> Unit)? = null,
) {
    BackHandler(enabled = true) { onBack() }

    val context = LocalContext.current
    val contentBackdrop = rememberGlassBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()

    fun openUrl(url: String) {
        if (onOpenUrl != null) {
            onOpenUrl(url)
            return
        }
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.onFailure {
            Toast.makeText(context, "未找到可用浏览器打开链接", Toast.LENGTH_SHORT).show()
        }
    }

    val deviceInfo = remember(context) { collectDeviceDiagnostics(context) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            GlassTopAppBar(
                title = "关于",
                subtitle = "AgyCLI Box v${BuildConfig.VERSION_NAME}",
                isContentScrolled = listState.canScrollBackward,
                backdrop = contentBackdrop,
                progressiveBlur = contentBackdrop != null,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = maxOf(innerPadding.calculateBottomPadding(), navBottom) + 24.dp,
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
                item(key = "about_header") {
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
                                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_TYPE}",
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
                }

                item(key = "device_title") {
                    SmallTitle(text = "本机信息 · ${deviceInfo.deviceName}")
                }
                item(key = "device_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = "设备型号",
                            summary = deviceInfo.model,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        BasicComponent(
                            title = "Android 版本",
                            summary = deviceInfo.androidVersion,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        BasicComponent(
                            title = "OS 版本",
                            summary = deviceInfo.osVersion,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        BasicComponent(
                            title = "内核版本",
                            summary = deviceInfo.kernelVersion,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        BasicComponent(
                            title = "CPU 架构",
                            summary = deviceInfo.cpuAbi,
                        )
                    }
                }

                item(key = "links_title") { SmallTitle(text = "项目与更新") }
                item(key = "links_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = "GitHub 项目主页",
                            summary = AppUpdateChecker.GITHUB_REPO_URL,
                            onClick = { openUrl(AppUpdateChecker.GITHUB_REPO_URL) },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = "版本发布页 (Releases)",
                            summary = "查看正式版与测试版历史更新记录",
                            onClick = { openUrl(AppUpdateChecker.GITHUB_RELEASES_URL) },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = if (isCheckingUpdate) "正在检查更新..." else "检查更新",
                            summary = "当前更新通道：${currentChannel.displayName} · 当前版本 v${BuildConfig.VERSION_NAME}",
                            enabled = !isCheckingUpdate,
                            onClick = onCheckUpdate,
                        )
                    }
                }

                item(key = "credits_title") { SmallTitle(text = "应用与致谢") }
                item(key = "credits_card") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = "作者",
                            summary = "Gemini&msls1441",
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        BasicComponent(
                            title = "应用包名",
                            summary = BuildConfig.APPLICATION_ID,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        BasicComponent(
                            title = "核心技术栈",
                            summary = "PRoot · Ubuntu 24.04 LTS arm64 · Termux TerminalView · Miuix HyperOS 4",
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = "复制设备与应用诊断信息",
                            summary = "将版本号、系统与内核信息复制到剪贴板",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                val text = buildString {
                                    appendLine("App: AgyCLI Box ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}")
                                    appendLine("Package: ${BuildConfig.APPLICATION_ID}")
                                    appendLine("Author: Gemini&msls1441")
                                    appendLine("Device: ${deviceInfo.deviceName} (${deviceInfo.model})")
                                    appendLine("Android: ${deviceInfo.androidVersion}")
                                    appendLine("OS: ${deviceInfo.osVersion}")
                                    appendLine("Kernel: ${deviceInfo.kernelVersion}")
                                    appendLine("ABI: ${deviceInfo.cpuAbi}")
                                }
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("AgyCLI Box Diagnostics", text))
                                Toast.makeText(context, "已复制诊断信息", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }

                item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(12.dp)) }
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
}

private data class DeviceDiagnostics(
    val deviceName: String,
    val model: String,
    val androidVersion: String,
    val osVersion: String,
    val kernelVersion: String,
    val cpuAbi: String,
)

private fun collectDeviceDiagnostics(context: Context): DeviceDiagnostics {
    val deviceName = runCatching {
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: "${Build.BRAND.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

    val osVer = readSystemProperty("ro.mi.os.version.incremental")
        ?: readSystemProperty("ro.miui.ui.version.name")
        ?: Build.DISPLAY

    val kernelVer = runCatching { Os.uname().release }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: System.getProperty("os.version")?.takeIf { it.isNotBlank() }
        ?: "Unknown"

    return DeviceDiagnostics(
        deviceName = deviceName,
        model = Build.MODEL,
        androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        osVersion = osVer,
        kernelVersion = kernelVer,
        cpuAbi = Build.SUPPORTED_ABIS.joinToString(", "),
    )
}

@SuppressLint("PrivateApi")
private fun readSystemProperty(key: String): String? {
    return runCatching {
        val sp = Class.forName("android.os.SystemProperties")
        val get = sp.getMethod("get", String::class.java, String::class.java)
        val value = get.invoke(null, key, "") as? String
        value?.takeIf { it.isNotBlank() }
    }.getOrNull()
}
