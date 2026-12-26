package com.msls1441.agyclibox.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.UpdateCheckOutcome
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Shared Miuix dialog presented when a newer Stable or Beta release is discovered.
 */
@Composable
fun UpdateAvailableDialog(
    update: UpdateCheckOutcome.UpdateAvailable,
    onDismiss: () -> Unit,
    onIgnoreVersion: ((String) -> Unit)? = null,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val release = update.release
    val accent = AgySemanticColors.accentColor()
    val channelColor = if (release.isPrerelease) {
        AgySemanticColors.warningColor()
    } else {
        AgySemanticColors.runningColor()
    }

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

    WindowDialog(
        show = true,
        title = "发现新版本 ${release.tagName}",
        summary = "当前版本 v${update.currentVersion.removePrefix("v")} → 最新版本 ${release.tagName}",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = if (release.isPrerelease) "测试版 (Beta)" else "正式版",
                    color = channelColor,
                )
                if (release.apkSizeBytes > 0L) {
                    StatusPill(
                        text = "APK ${formatBytes(release.apkSizeBytes)}",
                        color = accent,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp, max = 220.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = release.body.ifBlank { "查看 GitHub Release 页面了解本版本详细更新内容。" },
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Default,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }

            Button(
                onClick = {
                    val url = release.apkDownloadUrl ?: release.htmlUrl
                    openExternalUrl(url)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (release.apkDownloadUrl != null) "下载新版 APK" else "前往下载页面",
                    style = MiuixTheme.textStyles.button,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "GitHub 页面",
                    onClick = {
                        openExternalUrl(release.htmlUrl)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
                if (onIgnoreVersion != null) {
                    TextButton(
                        text = "忽略此版",
                        onClick = {
                            onIgnoreVersion(release.tagName)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    TextButton(
                        text = "稍后",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
