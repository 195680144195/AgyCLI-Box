package com.msls1441.agyclibox.ui.files

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

data class HtmlViewerSession(
    val container: ContainerConfig,
    val entry: ContainerFileEntry,
    val hostFile: File,
)

/**
 * Pure Miuix HyperOS 4 HTML file viewer powered by Android WebView.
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
    val context = LocalContext.current
    val pageBg = MiuixTheme.colorScheme.surface

    var htmlContent by remember(session.hostFile.absolutePath) { mutableStateOf<String?>(null) }
    var loadError by remember(session.hostFile.absolutePath) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val moreAnchor = rememberGlassPopupAnchor()

    LaunchedEffect(session.hostFile.absolutePath, reloadNonce) {
        isPageLoading = true
        loadError = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val maxHtmlBytes = 6L * 1024L * 1024L
                val fileSize = session.hostFile.length()
                require(fileSize <= maxHtmlBytes) {
                    "HTML 文件过大 (${formatBytes(fileSize)})，超过内置预览 6 MB 上限，请使用外部浏览器或文本高速查看打开。"
                }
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
        when {
            showOverflowMenu -> showOverflowMenu = false
            wv != null && wv.canGoBack() -> wv.goBack()
            else -> onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.apply {
                    onPause()
                    stopLoading()
                    webChromeClient = null
                    webViewClient = WebViewClient()
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
            }
            webViewRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                GlassTopAppBar(
                    title = session.entry.name,
                    subtitle = "HTML 预览 · ${formatBytes(session.entry.sizeBytes)}",
                    expandable = false,
                    backdrop = null,
                    navigationIcon = {
                        GlassIconButton(
                            onClick = {
                                val wv = webViewRef
                                if (wv != null && wv.canGoBack()) {
                                    wv.goBack()
                                } else {
                                    onClose()
                                }
                            },
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                                contentDescription = "返回",
                                modifier = Modifier.size(28.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    },
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassIconButton(onClick = onEditSource) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                                    contentDescription = "编辑 HTML 源码",
                                    modifier = Modifier.size(26.dp),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                            GlassIconButton(onClick = { reloadNonce++ }) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                    contentDescription = "刷新",
                                    modifier = Modifier.size(26.dp),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                            GlassIconButton(onClick = onShare) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Share),
                                    contentDescription = "分享",
                                    modifier = Modifier.size(26.dp),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                            GlassIconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.glassPopupAnchor(
                                    anchor = moreAnchor,
                                    cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                                    floating = true,
                                ),
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                                    contentDescription = "更多",
                                    modifier = Modifier
                                        .size(26.dp)
                                        .glassPopupAnchorContent(moreAnchor),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = maxOf(innerPadding.calculateBottomPadding(), navBottom),
                    ),
            ) {
                val content = htmlContent
                val err = loadError
                if (err != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title = "HTML 加载失败",
                                summary = err,
                            )
                        }
                    }
                } else if (content != null) {
                    val parentCanonicalDir = remember(session.hostFile.absolutePath) {
                        session.hostFile.parentFile?.canonicalFile
                    }
                    val baseDirUrl = remember(session.hostFile.absolutePath) {
                        val rawUri = session.hostFile.parentFile?.toURI()?.toASCIIString() ?: "file:///"
                        if (rawUri.endsWith("/")) rawUri else "$rawUri/"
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
                                    // Sandbox preview: block raw file:// / content:// access and cross-file reads.
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    @Suppress("DEPRECATION")
                                    allowFileAccessFromFileURLs = false
                                    @Suppress("DEPRECATION")
                                    allowUniversalAccessFromFileURLs = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        isAlgorithmicDarkeningAllowed = isDark
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        if (request?.isForMainFrame == false) return false
                                        val reqUri = request?.url ?: return true
                                        val scheme = reqUri.scheme?.lowercase()
                                        if (scheme == "about" || scheme == "data") {
                                            return false
                                        }
                                        if (scheme == "http" || scheme == "https" || scheme == "mailto") {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, reqUri).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    },
                                                )
                                            }.onFailure {
                                                Toast.makeText(context, "未找到可用浏览器打开链接", Toast.LENGTH_SHORT).show()
                                            }
                                            return true
                                        }
                                        if (scheme == "file") {
                                            val root = parentCanonicalDir ?: return true
                                            val rawPath = reqUri.path ?: return true
                                            val target = runCatching { File(rawPath).canonicalFile }.getOrNull()
                                            val isAllowedHtml = target != null &&
                                                target.isFile &&
                                                target.toPath().startsWith(root.toPath()) &&
                                                (target.extension.equals("html", ignoreCase = true) ||
                                                    target.extension.equals("htm", ignoreCase = true))
                                            return !isAllowedHtml
                                        }
                                        // Block content://, intent://, javascript: main-frame escapes
                                        return true
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): WebResourceResponse? {
                                        val reqUri = request?.url ?: return null
                                        if (reqUri.scheme.equals("file", ignoreCase = true)) {
                                            val blocked = {
                                                WebResourceResponse(
                                                    "text/plain",
                                                    "UTF-8",
                                                    403,
                                                    "Forbidden",
                                                    emptyMap(),
                                                    ByteArrayInputStream(ByteArray(0)),
                                                )
                                            }
                                            val root = parentCanonicalDir ?: return blocked()
                                            // Use Uri.path so ?query and #fragment never crash File(URI).
                                            val rawPath = reqUri.path ?: return blocked()
                                            val target = runCatching { File(rawPath).canonicalFile }.getOrNull()
                                            if (target == null ||
                                                !target.toPath().startsWith(root.toPath()) ||
                                                !target.isFile
                                            ) {
                                                return blocked()
                                            }
                                            val mime = com.msls1441.agyclibox.engine.ContainerFileManager.guessMimeType(target.name)
                                            val isTextual = mime.startsWith("text/") ||
                                                mime == "application/javascript" ||
                                                mime == "application/json" ||
                                                mime == "application/xml" ||
                                                mime == "image/svg+xml"
                                            return runCatching {
                                                WebResourceResponse(
                                                    mime,
                                                    if (isTextual) "UTF-8" else null,
                                                    FileInputStream(target),
                                                )
                                            }.getOrNull()
                                        }
                                        return null
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isPageLoading = false
                                        pageProgress = 100
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            isPageLoading = false
                                            loadError = error?.description?.toString()?.ifBlank { null }
                                                ?: "HTML 页面渲染出错"
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?,
                                    ): Boolean {
                                        runCatching {
                                            (view?.parent as? ViewGroup)?.removeView(view)
                                            view?.destroy()
                                        }
                                        if (webViewRef === view) webViewRef = null
                                        isPageLoading = false
                                        loadError = "WebView 渲染进程异常终止，请点击刷新或使用外部浏览器打开。"
                                        return true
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
                            wv.setBackgroundColor(pageBg.toArgb())
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                wv.settings.isAlgorithmicDarkeningAllowed = isDark
                            }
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

        GlassIconDropdownMenu(
            show = showOverflowMenu,
            onDismissRequest = { showOverflowMenu = false },
            anchor = moreAnchor,
            anchorContent = {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            },
            entries = listOf(
                DropdownEntry(
                    items = listOf(
                        DropdownItem(text = "编辑 HTML 源码", onClick = onEditSource),
                        DropdownItem(text = "分享文件", onClick = onShare),
                        DropdownItem(text = "用其他应用打开", onClick = onOpenExternal),
                        DropdownItem(text = "填入路径到终端", onClick = onInsertPath),
                    ),
                ),
            ),
            backdrop = null,
            collapseOnSelection = true,
        )
    }
}
