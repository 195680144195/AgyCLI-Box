package com.msls1441.agyclibox.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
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
 * HyperOS-styled bottom-up action sheet presented before jumping to an external browser,
 * allowing the user to copy the URL or open it in the system browser.
 */
@Composable
fun BrowserUrlActionSheet(
    url: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visible = !url.isNullOrBlank()
    var lastShownUrl by remember { mutableStateOf("") }
    if (!url.isNullOrBlank()) {
        lastShownUrl = url
    }

    BackHandler(enabled = visible) {
        onDismiss()
    }

    val displayUrl = lastShownUrl
    val displayHost = remember(displayUrl) {
        BrowserUrlPromptQueue.extractDisplayHost(displayUrl)
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = tween(260, easing = FastOutSlowInEasing),
            ) { fullHeight -> fullHeight } + fadeIn(tween(160)),
            exit = slideOutVertically(
                animationSpec = tween(210, easing = FastOutSlowInEasing),
            ) { fullHeight -> fullHeight } + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MiuixTheme.colorScheme.surface,
                shadowElevation = 16.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Drag handle pill
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "打开外部链接",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (displayHost.isNotEmpty()) {
                                StatusPill(
                                    text = displayHost,
                                    color = AgySemanticColors.accentColor(),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "×",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            0.5.dp,
                            MiuixTheme.colorScheme.outline.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 112.dp),
                    ) {
                        Text(
                            text = displayUrl,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }

                    DialogActionFooter(
                        negativeText = "复制链接",
                        positiveText = "打开浏览器",
                        onNegative = {
                            if (displayUrl.isNotBlank()) {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("AgyCLI URL", displayUrl))
                                Toast.makeText(context, "已复制链接到剪贴板", Toast.LENGTH_SHORT).show()
                            }
                            onDismiss()
                        },
                        onPositive = {
                            val target = displayUrl
                            onDismiss()
                            if (target.isNotBlank()) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        },
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "未找到可用浏览器打开链接", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
