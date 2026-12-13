package com.msls1441.agyclibox.ui.about

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.BuildConfig
import com.msls1441.agyclibox.engine.AppUpdateChecker
import com.msls1441.agyclibox.model.UpdateChannel
import com.msls1441.agyclibox.ui.components.TerminalTabIcon
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * HyperCeiler-inspired full-screen About page with atmospheric gradient hero,
 * device diagnostics card, and AgyCLI Box credits.
 * Author: Gemini&msls1441
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    currentChannel: UpdateChannel = UpdateChannel.STABLE,
    isCheckingUpdate: Boolean = false,
    onCheckUpdate: () -> Unit = {},
) {
    BackHandler(enabled = true) { onBack() }

    val context = LocalContext.current
    fun openUrl(url: String) {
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
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val surfaceColor = MiuixTheme.colorScheme.surface

    val heroBrush = remember(isDark, surfaceColor) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0A1638),
                    Color(0xFF13295E),
                    surfaceColor,
                ),
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFD5E3FF),
                    Color(0xFFE9F0FF),
                    surfaceColor,
                ),
            )
        }
    }

    val deviceInfo = remember(context) { collectDeviceDiagnostics(context) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            // Atmospheric gradient hero extending seamlessly behind status bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(heroBrush)
                    .statusBarsPadding()
                    .padding(bottom = 28.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Back,
                        contentDescription = "返回",
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF2563EB),
                                        Color(0xFF1D4ED8),
                                    ),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = TerminalTabIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "AgyCLI Box",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${BuildConfig.VERSION_NAME} | ${BuildConfig.BUILD_TYPE}",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Author: Gemini&msls1441",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Device Info Card (HyperOS stacked label-under-value rows)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    insideMargin = PaddingValues(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = deviceInfo.deviceName,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "本机信息",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HyperOsStackedRow(value = deviceInfo.model, label = "设备型号")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    HyperOsStackedRow(value = deviceInfo.androidVersion, label = "Android 版本")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    HyperOsStackedRow(value = deviceInfo.osVersion, label = "OS 版本")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    HyperOsStackedRow(value = deviceInfo.cpuAbi, label = "CPU 架构")
                }

                // GitHub & Update Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                ) {
                    ArrowPreference(
                        title = "GitHub 项目主页",
                        summary = AppUpdateChecker.GITHUB_REPO_URL,
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Info,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { openUrl(AppUpdateChecker.GITHUB_REPO_URL) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "版本发布页 (Releases)",
                        summary = "查看正式版与测试版历史更新记录",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Download,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { openUrl(AppUpdateChecker.GITHUB_RELEASES_URL) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = if (isCheckingUpdate) "正在检查更新..." else "检查更新",
                        summary = "当前更新通道：${currentChannel.displayName} · 当前版本 v${BuildConfig.VERSION_NAME}",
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
                }

                // App & Credits Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    insideMargin = PaddingValues(18.dp),
                ) {
                    Text(
                        text = "应用与致谢",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    HyperOsStackedRow(value = "Gemini&msls1441", label = "作者")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    HyperOsStackedRow(value = BuildConfig.APPLICATION_ID, label = "应用包名")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    HyperOsStackedRow(
                        value = "PRoot · Ubuntu 24.04 LTS arm64 · Termux TerminalView · Miuix HyperOS",
                        label = "核心技术栈",
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .clickable {
                                val text = buildString {
                                    appendLine("App: AgyCLI Box ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}")
                                    appendLine("Package: ${BuildConfig.APPLICATION_ID}")
                                    appendLine("Author: Gemini&msls1441")
                                    appendLine("Device: ${deviceInfo.deviceName} (${deviceInfo.model})")
                                    appendLine("Android: ${deviceInfo.androidVersion}")
                                    appendLine("OS: ${deviceInfo.osVersion}")
                                    appendLine("ABI: ${deviceInfo.cpuAbi}")
                                }
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("AgyCLI Box Diagnostics", text))
                                Toast.makeText(context, "已复制诊断信息", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Copy,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "一键复制设备与应用诊断信息",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun HyperOsStackedRow(
    value: String,
    label: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

private data class DeviceDiagnostics(
    val deviceName: String,
    val model: String,
    val androidVersion: String,
    val osVersion: String,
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

    return DeviceDiagnostics(
        deviceName = deviceName,
        model = Build.MODEL,
        androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        osVersion = osVer,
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
