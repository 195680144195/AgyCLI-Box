package com.msls1441.agyclibox.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.net.URI

/**
 * Thread-safe FIFO queue backing the global bottom-up browser URL confirmation sheet.
 */
class BrowserUrlPromptQueue {

    private val lock = Any()
    private val pendingQueue = ArrayDeque<String>()
    private val _currentUrl = MutableStateFlow<String?>(null)
    val currentUrl: StateFlow<String?> = _currentUrl.asStateFlow()

    fun enqueue(rawUrl: String) {
        val url = rawUrl.trim()
        if (url.isEmpty()) return
        synchronized(lock) {
            val active = _currentUrl.value
            if (active == url || pendingQueue.lastOrNull() == url) {
                return
            }
            if (active == null) {
                _currentUrl.value = url
            } else {
                pendingQueue.addLast(url)
            }
        }
    }

    fun dismissCurrent() {
        synchronized(lock) {
            _currentUrl.value = pendingQueue.removeFirstOrNull()
        }
    }

    companion object {
        fun extractDisplayHost(url: String): String {
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return ""
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return ""
            return if (uri.port in 1..65535) "$host:${uri.port}" else host
        }
    }
}

/**
 * Pure Miuix HyperOS 4 [GlassBottomSheet] presented before jumping to an external browser,
 * allowing the user to copy the URL or open it in the system browser.
 */
@Composable
fun BrowserUrlActionSheet(
    url: String?,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissFinished: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val visible = !url.isNullOrBlank()
    var lastShownUrl by remember { mutableStateOf("") }
    if (!url.isNullOrBlank()) {
        lastShownUrl = url
    }

    val displayUrl = lastShownUrl
    val displayHost = remember(displayUrl) {
        BrowserUrlPromptQueue.extractDisplayHost(displayUrl)
    }

    GlassBottomSheet(
        show = visible,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        backdrop = backdrop,
        title = "打开外部链接",
        modifier = modifier,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = displayHost.ifEmpty { "外部链接" },
                    summary = displayUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = {
                        if (displayUrl.isNotBlank()) {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("AgyCLI URL", displayUrl))
                            Toast.makeText(context, "已复制链接到剪贴板", Toast.LENGTH_SHORT).show()
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "复制链接",
                        style = MiuixTheme.textStyles.button,
                    )
                }
                GlassDialogButton(
                    onClick = {
                        val target = displayUrl
                        onDismiss()
                        if (target.isNotBlank()) {
                            val parsedScheme = runCatching { URI(target).scheme?.lowercase() }.getOrNull()
                            if (parsedScheme == "http" || parsedScheme == "https" || parsedScheme == "mailto") {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        },
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "未找到可用浏览器打开链接", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "已拦截不受支持的链接协议", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "打开浏览器",
                        style = MiuixTheme.textStyles.button,
                    )
                }
            }
        }
    }
}
