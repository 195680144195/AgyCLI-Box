package com.msls1441.agyclibox.ui.files

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Refresh
import java.io.File

data class HtmlViewerSession(
    val container: ContainerConfig,
    val entry: ContainerFileEntry,
    val hostFile: File,
)

private val HtmlShareIcon: ImageVector by lazy {
    ImageVector.Builder("HtmlShareIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 3f); lineTo(12f, 15f)
            moveTo(7.5f, 7.5f); lineTo(12f, 3f); lineTo(16.5f, 7.5f)
            moveTo(5f, 13f); lineTo(5f, 19f); quadTo(5f, 21f, 7f, 21f); lineTo(17f, 21f); quadTo(19f, 21f, 19f, 19f); lineTo(19f, 13f)
        }
    }.build()
}

/**
 * Built-in full-screen HTML file viewer powered by Android WebView with 1-tap toggle to
 * source code editing, refresh, sharing, and relative asset resolution (`file://<parentDir>/`).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlFileViewerOverlay(
    session: HtmlViewerSession,
    isDark: Boolean,
    onEditSource: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onInsertPath: () -> Unit,
    onClose: () -> Unit,
) {
    val toolbarBg = if (isDark) Color(0xFF1F242D) else Color(0xFFF3F5F8)
    val toolbarText = if (isDark) Color(0xFFE6EDF3) else Color(0xFF1F2328)
    val toolbarSubtext = if (isDark) Color(0xFF8B949E) else Color(0xFF656D76)
    val dividerColor = if (isDark) Color(0xFF2D3440) else Color(0xFFD8DEE4)
    val accent = if (isDark) Color(0xFF58A6FF) else Color(0xFF0969DA)
    val dialogBg = if (isDark) Color(0xFF222730) else Color(0xFFFFFFFF)
    val pageBg = if (isDark) Color(0xFF161A20) else Color(0xFFFFFFFF)

    var htmlContent by remember(session.hostFile.absolutePath) { mutableStateOf<String?>(null) }
    var loadError by remember(session.hostFile.absolutePath) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(session.hostFile.absolutePath, reloadNonce) {
        isPageLoading = true
        loadError = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                session.hostFile.readText(Charsets.UTF_8)
            }
        }
        result.onSuccess { text ->
            htmlContent = text
        }.onFailure { err ->
            loadError = err.message ?: "无法读取 HTML 文件"
            isPageLoading = false
        }
    }

    BackHandler(enabled = true) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    removeAllViews()
                    destroy()
                }
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(toolbarBg)
                .statusBarsPadding()
                .height(50.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Back,
                    contentDescription = "返回",
                    tint = toolbarText,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                BasicText(
                    text = session.entry.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = toolbarText,
                    ),
                )
                BasicText(
                    text = "HTML 预览 · ${formatBytes(session.entry.sizeBytes)}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = toolbarSubtext,
                    ),
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .clickable(onClick = onEditSource)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "编辑",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    ),
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        reloadNonce++
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Refresh,
                    contentDescription = "刷新",
                    tint = toolbarText,
                    modifier = Modifier.size(19.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onShare),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HtmlShareIcon,
                    contentDescription = "分享",
                    tint = toolbarText,
                    modifier = Modifier.size(19.dp),
                )
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { showOverflowMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.More,
                        contentDescription = "更多",
                        tint = toolbarText,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    containerColor = dialogBg,
                ) {
                    DropdownMenuItem(
                        text = { Text("编辑 HTML 源码", fontSize = 13.sp, color = accent, fontWeight = FontWeight.SemiBold) },
                        onClick = {
                            showOverflowMenu = false
                            onEditSource()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("分享文件", fontSize = 13.sp, color = toolbarText) },
                        onClick = {
                            showOverflowMenu = false
                            onShare()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("用其他应用打开", fontSize = 13.sp, color = toolbarText) },
                        onClick = {
                            showOverflowMenu = false
                            onOpenExternal()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("填入路径到终端", fontSize = 13.sp, color = toolbarText) },
                        onClick = {
                            showOverflowMenu = false
                            onInsertPath()
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(dividerColor),
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val content = htmlContent
            val err = loadError
            if (err != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "HTML 加载失败：$err",
                        style = TextStyle(fontSize = 14.sp, color = toolbarSubtext),
                    )
                }
            } else if (content != null) {
                val baseDirUrl = remember(session.hostFile.absolutePath) {
                    val parent = session.hostFile.parentFile?.absolutePath ?: "/"
                    "file://$parent/"
                }
                val loadKey = "$reloadNonce:${session.hostFile.absolutePath}"
                var lastLoadedKey by remember { mutableStateOf("") }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(pageBg.toArgb())
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                allowFileAccess = true
                                allowContentAccess = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isPageLoading = false
                                    pageProgress = 100
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = newProgress.coerceIn(0, 100)
                                    if (newProgress >= 100) {
                                        isPageLoading = false
                                    }
                                }
                            }
                            webViewRef = this
                        }
                    },
                    update = { wv ->
                        webViewRef = wv
                        if (lastLoadedKey != loadKey) {
                            lastLoadedKey = loadKey
                            isPageLoading = true
                            wv.loadDataWithBaseURL(baseDirUrl, content, "text/html", "UTF-8", null)
                        }
                    },
                )
            }

            if (isPageLoading) {
                if (pageProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { pageProgress / 100f },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}
