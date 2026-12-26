package com.msls1441.agyclibox.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.engine.UpdateCheckOutcome
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Pure Miuix HyperOS 4 [GlassDialog] presented when a newer Stable or Beta release is discovered.
 */
@Composable
fun UpdateAvailableDialog(
    show: Boolean,
    update: UpdateCheckOutcome.UpdateAvailable?,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    onIgnoreVersion: ((String) -> Unit)? = null,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val release = update?.release

    fun openExternalUrl(url: String) {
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

    GlassDialog(
        show = show && update != null,
        backdrop = backdrop,
        title = release?.let { "发现新版本 ${it.tagName}" },
        summary = update?.let {
            "当前版本 v${it.currentVersion.removePrefix("v")} → 最新版本 ${it.release.tagName}"
        },
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
    ) {
        if (release != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    val channelLabel = if (release.isPrerelease) "测试版 (Beta)" else "正式版"
                    val sizeSummary = if (release.apkSizeBytes > 0L) {
                        "安装包大小：${formatBytes(release.apkSizeBytes)}"
                    } else {
                        null
                    }
                    BasicComponent(
                        title = channelLabel,
                        summary = sizeSummary,
                    )
                }

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = release.body.ifBlank { "查看 GitHub Release 页面了解本版本详细更新内容。" },
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp, max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                GlassDialogButton(
                    onClick = {
                        val url = release.apkDownloadUrl ?: release.htmlUrl
                        openExternalUrl(url)
                        onDismiss()
                    },
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (release.apkDownloadUrl != null) "下载新版 APK" else "前往下载页面",
                        style = MiuixTheme.textStyles.button,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = {
                            openExternalUrl(release.htmlUrl)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "GitHub 页面",
                            style = MiuixTheme.textStyles.button,
                        )
                    }
                    if (onIgnoreVersion != null) {
                        GlassDialogButton(
                            onClick = {
                                onIgnoreVersion(release.tagName)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "忽略此版",
                                style = MiuixTheme.textStyles.button,
                            )
                        }
                    } else {
                        GlassDialogButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "稍后",
                                style = MiuixTheme.textStyles.button,
                            )
                        }
                    }
                }
            }
        }
    }
}
