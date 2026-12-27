package com.msls1441.agyclibox.webui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Retains live [WebView] instances per container across bottom-tab switches so switching
 * between GUI / 终端 / 容器 / 设置 never reloads the Antigravity WebUI or drops WebSockets.
 */
class WebUiWebViewPool {

    class Entry(
        val containerId: String,
        val webView: WebView,
    ) {
        var loadedRawHubUrl: String? = null
        var loadedRevision: Long = -1L
        var expectedPort: Int? = null
        var retryCount: Int = 0
        var pendingRetry: Boolean = false
        var isDestroyed: Boolean = false
        var lastBackgroundColorArgb: Int = AndroidColor.TRANSPARENT

        var isPageLoading by mutableStateOf(true)
        var pageProgress by mutableIntStateOf(0)
        var hasRenderedFirstPage by mutableStateOf(false)
        var canGoBack by mutableStateOf(false)
        var pageErrorMessage by mutableStateOf<String?>(null)
        var consoleLogs by mutableStateOf<List<String>>(emptyList())

        var callbackOwner: Any? = null
        var onOpenExternalUrl: ((String) -> Unit)? = null
        var onRequestFileChooser: ((Intent, ValueCallback<Array<Uri>>) -> Unit)? = null
        var onRequestWebPermission: ((PermissionRequest, Int?) -> Unit)? = null
        var onCancelWebPermission: ((PermissionRequest) -> Unit)? = null
        val activePopupCatchers = mutableListOf<WebView>()
    }

    private val entries = LinkedHashMap<String, Entry>()

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(
        context: Context,
        containerId: String,
        backgroundColorArgb: Int,
        onOpenExternalUrl: (String) -> Unit,
        onRequestFileChooser: (Intent, ValueCallback<Array<Uri>>) -> Unit,
        onRequestWebPermission: (PermissionRequest, Int?) -> Unit,
        onCancelWebPermission: (PermissionRequest) -> Unit,
    ): Entry {
        val existing = entries[containerId]
        if (existing != null) {
            existing.onOpenExternalUrl = onOpenExternalUrl
            existing.onRequestFileChooser = onRequestFileChooser
            existing.onRequestWebPermission = onRequestWebPermission
            existing.onCancelWebPermission = onCancelWebPermission
            if (existing.lastBackgroundColorArgb != backgroundColorArgb) {
                existing.lastBackgroundColorArgb = backgroundColorArgb
                existing.webView.setBackgroundColor(backgroundColorArgb)
            }
            return existing
        }

        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setLayerType(View.LAYER_TYPE_NONE, null)
            setBackgroundColor(backgroundColorArgb)
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isFocusable = true
            isFocusableInTouchMode = true

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                textZoom = 100
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(true)
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                // Prevent OEM/HyperOS algorithmic dark-mode inversion from fighting the WebUI theme
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    isAlgorithmicDarkeningAllowed = false
                }
            }
        }

        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(webView, false)
        }

        val entry = Entry(containerId = containerId, webView = webView).apply {
            this.lastBackgroundColorArgb = backgroundColorArgb
            this.onOpenExternalUrl = onOpenExternalUrl
            this.onRequestFileChooser = onRequestFileChooser
            this.onRequestWebPermission = onRequestWebPermission
            this.onCancelWebPermission = onCancelWebPermission
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                // Never hijack subframe / iframe loads inside the WebUI app
                if (request?.isForMainFrame == false) {
                    return false
                }
                val url = request?.url?.toString() ?: return false
                if (WebUiProtocolHelpers.isLocalHubUrl(url, entry.expectedPort)) {
                    return false
                }
                if (url.startsWith("http://", ignoreCase = true) ||
                    url.startsWith("https://", ignoreCase = true) ||
                    url.startsWith("mailto:", ignoreCase = true)
                ) {
                    entry.onOpenExternalUrl?.invoke(url)
                    return true
                }
                if (url.startsWith("about:", ignoreCase = true) ||
                    url.startsWith("blob:", ignoreCase = true) ||
                    url.startsWith("data:", ignoreCase = true)
                ) {
                    return false
                }
                // Block untrusted non-http(s) schemes (intent://, file://, javascript://, etc.)
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                entry.pendingRetry = false
                entry.isPageLoading = true
                entry.pageErrorMessage = null
                entry.canGoBack = view?.canGoBack() == true
                if (WebUiProtocolHelpers.isLocalHubUrl(url, entry.expectedPort)) {
                    view?.evaluateJavascript(ANDROID_WEBVIEW_AUDIO_SHIM_JS, null)
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                if (WebUiProtocolHelpers.isLocalHubUrl(url, entry.expectedPort) &&
                    !entry.pendingRetry &&
                    entry.pageErrorMessage == null
                ) {
                    entry.retryCount = 0
                    entry.canGoBack = view?.canGoBack() == true
                    view?.evaluateJavascript(ANDROID_WEBVIEW_AUDIO_SHIM_JS, null)
                    entry.hasRenderedFirstPage = true
                    entry.isPageLoading = false
                    entry.pageProgress = 100
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                entry.canGoBack = view?.canGoBack() == true
                if (WebUiProtocolHelpers.isLocalHubUrl(url, entry.expectedPort)) {
                    view?.evaluateJavascript(ANDROID_WEBVIEW_AUDIO_SHIM_JS, null)
                }
                if (!entry.pendingRetry && entry.pageErrorMessage == null) {
                    entry.retryCount = 0
                    entry.pageProgress = 100
                    entry.isPageLoading = false
                    entry.hasRenderedFirstPage = true
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame != true) return
                val desc = error?.description?.toString().orEmpty()
                if (entry.retryCount < MAX_INITIAL_LOAD_RETRIES && entry.loadedRawHubUrl != null) {
                    entry.retryCount += 1
                    entry.pendingRetry = true
                    entry.isPageLoading = true
                    entry.pageErrorMessage = null
                    val targetUrl = request.url?.toString()
                    val scheduledRevision = entry.loadedRevision
                    view?.postDelayed(
                        {
                            if (!entry.isDestroyed &&
                                entries[containerId] === entry &&
                                entry.loadedRevision == scheduledRevision &&
                                entry.pendingRetry
                            ) {
                                if (!targetUrl.isNullOrBlank()) {
                                    view.loadUrl(targetUrl)
                                } else {
                                    view.reload()
                                }
                            }
                        },
                        RETRY_DELAY_MS,
                    )
                    return
                }
                entry.isPageLoading = false
                entry.pageErrorMessage = desc.ifBlank { "WebUI 页面连接失败" }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (entry.pendingRetry) return
                entry.pageProgress = newProgress.coerceIn(0, 100)
                if (newProgress >= 100 && entry.pageErrorMessage == null) {
                    entry.isPageLoading = false
                    entry.hasRenderedFirstPage = true
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    val level = consoleMessage.messageLevel()
                    val msg = consoleMessage.message().orEmpty()
                    val isAudioOrVoice = msg.contains("audio", ignoreCase = true) ||
                        msg.contains("mic", ignoreCase = true) ||
                        msg.contains("voice", ignoreCase = true) ||
                        msg.contains("dictat", ignoreCase = true) ||
                        msg.contains("worklet", ignoreCase = true) ||
                        msg.contains("permission", ignoreCase = true)
                    if (level == ConsoleMessage.MessageLevel.ERROR ||
                        level == ConsoleMessage.MessageLevel.WARNING ||
                        isAudioOrVoice
                    ) {
                        val line = "[${level.name}] $msg"
                        Log.d(LOG_TAG, line)
                        val updated = (entry.consoleLogs + line).takeLast(MAX_CONSOLE_LOGS)
                        entry.consoleLogs = updated
                    }
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val handler = entry.onRequestWebPermission
                if (handler != null) {
                    handler.invoke(request, entry.expectedPort)
                } else {
                    runCatching { request.deny() }
                }
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                if (request == null) return
                entry.onCancelWebPermission?.invoke(request)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?,
            ): Boolean {
                if (filePathCallback == null) return false
                val callback = entry.onRequestFileChooser
                if (callback == null) {
                    filePathCallback.onReceiveValue(null)
                    return true
                }
                val intent = runCatching {
                    fileChooserParams?.createIntent()
                }.getOrNull() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    if (fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
                callback.invoke(intent, filePathCallback)
                return true
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
            ): Boolean {
                if (!isUserGesture) return false
                val hostView = view ?: return false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val popupCatcher = WebView(hostView.context)
                lateinit var timeoutRunnable: Runnable
                fun disposePopup() {
                    if (!entry.activePopupCatchers.remove(popupCatcher)) return
                    popupCatcher.removeCallbacks(timeoutRunnable)
                    popupCatcher.post { destroyWebViewSafely(popupCatcher) }
                }
                timeoutRunnable = Runnable { disposePopup() }
                popupCatcher.apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            popupView: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val targetUrl = request?.url?.toString()
                            if (!targetUrl.isNullOrBlank()) {
                                if (WebUiProtocolHelpers.isLocalHubUrl(targetUrl, entry.expectedPort)) {
                                    entry.webView.loadUrl(targetUrl)
                                } else if (targetUrl.startsWith("http://", ignoreCase = true) ||
                                    targetUrl.startsWith("https://", ignoreCase = true) ||
                                    targetUrl.startsWith("mailto:", ignoreCase = true)
                                ) {
                                    entry.onOpenExternalUrl?.invoke(targetUrl)
                                }
                            }
                            disposePopup()
                            return true
                        }
                    }
                }
                entry.activePopupCatchers.add(popupCatcher)
                // Guarantee popupCatcher cleanup even if target page opens about:blank and never navigates.
                popupCatcher.postDelayed(timeoutRunnable, POPUP_CATCHER_TIMEOUT_MS)
                transport.webView = popupCatcher
                resultMsg.sendToTarget()
                return true
            }
        }

        entries[containerId] = entry
        return entry
    }

    fun getExisting(containerId: String): Entry? = entries[containerId]

    fun loadIfNeeded(
        entry: Entry,
        rawHubUrl: String,
        port: Int?,
        revision: Long,
        isDark: Boolean,
    ) {
        val needsLoad = entry.loadedRawHubUrl != rawHubUrl || entry.loadedRevision != revision
        entry.expectedPort = port ?: WebUiProtocolHelpers.extractPortFromUrl(rawHubUrl)
        if (!needsLoad) return

        entry.loadedRawHubUrl = rawHubUrl
        entry.loadedRevision = revision
        entry.retryCount = 0
        entry.pendingRetry = false
        entry.pageErrorMessage = null
        entry.pageProgress = 5
        entry.isPageLoading = true
        entry.hasRenderedFirstPage = false
        val themedUrl = WebUiProtocolHelpers.buildThemedUrl(rawHubUrl, isDark = isDark)
        entry.webView.loadUrl(themedUrl)
    }

    fun updateBackgroundColor(entry: Entry, backgroundColorArgb: Int) {
        if (entry.lastBackgroundColorArgb != backgroundColorArgb) {
            entry.lastBackgroundColorArgb = backgroundColorArgb
            entry.webView.setBackgroundColor(backgroundColorArgb)
        }
    }

    fun reload(containerId: String, isDark: Boolean) {
        val entry = entries[containerId] ?: return
        entry.retryCount = 0
        entry.pendingRetry = false
        entry.pageErrorMessage = null
        entry.pageProgress = 5
        entry.isPageLoading = true
        val rawUrl = entry.loadedRawHubUrl
        if (!rawUrl.isNullOrBlank()) {
            entry.webView.loadUrl(WebUiProtocolHelpers.buildThemedUrl(rawUrl, isDark = isDark))
        } else {
            entry.webView.reload()
        }
    }

    fun attachCallbacks(
        entry: Entry,
        owner: Any,
        onOpenExternalUrl: (String) -> Unit,
        onRequestFileChooser: (Intent, ValueCallback<Array<Uri>>) -> Unit,
        onRequestWebPermission: (PermissionRequest, Int?) -> Unit,
        onCancelWebPermission: (PermissionRequest) -> Unit,
    ) {
        entry.callbackOwner = owner
        entry.onOpenExternalUrl = onOpenExternalUrl
        entry.onRequestFileChooser = onRequestFileChooser
        entry.onRequestWebPermission = onRequestWebPermission
        entry.onCancelWebPermission = onCancelWebPermission
    }

    fun clearCallbacksIfOwner(entry: Entry, owner: Any) {
        if (entry.callbackOwner === owner) {
            clearCallbacks(entry)
        }
    }

    fun clearCallbacks(entry: Entry) {
        entry.callbackOwner = null
        entry.onOpenExternalUrl = null
        entry.onRequestFileChooser = null
        entry.onRequestWebPermission = null
        entry.onCancelWebPermission = null
    }

    fun evict(containerId: String) {
        val removed = entries.remove(containerId) ?: return
        removed.isDestroyed = true
        clearCallbacks(removed)
        val popups = removed.activePopupCatchers.toList()
        removed.activePopupCatchers.clear()
        popups.forEach { destroyWebViewSafely(it) }
        destroyWebViewSafely(removed.webView)
    }

    fun destroyAll() {
        val snapshot = entries.values.toList()
        entries.clear()
        snapshot.forEach {
            it.isDestroyed = true
            clearCallbacks(it)
            val popups = it.activePopupCatchers.toList()
            it.activePopupCatchers.clear()
            popups.forEach { p -> destroyWebViewSafely(p) }
            destroyWebViewSafely(it.webView)
        }
    }

    private fun destroyWebViewSafely(webView: WebView) {
        runCatching {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
            webView.destroy()
        }
    }

    companion object {
        private const val LOG_TAG = "AgyWebUI"
        private const val MAX_INITIAL_LOAD_RETRIES = 4
        private const val RETRY_DELAY_MS = 700L
        private const val POPUP_CATCHER_TIMEOUT_MS = 5_000L
        private const val MAX_CONSOLE_LOGS = 80

        /**
         * Android Chromium WebView compatibility shim for Antigravity WebUI microphone capture:
         * 1. Strips `sinkId: { type: "none" }` when constructing `AudioContext`, because Android
         *    WebView's silent-sink AudioContext can hang indefinitely in `AudioContext.resume()`
         *    or stall `AudioWorklet` callbacks (leaving the mic button stuck spinning).
         * 2. Guards `AudioContext.prototype.resume()` and `AudioWorklet.prototype.addModule()`
         *    with bounded timeouts so AudioWorklet cleanly falls back to `ScriptProcessorNode`
         *    if a device WebView blocks or stalls worklet loading.
         * 3. Simplifies `getUserMedia` `deviceId: { exact: "default" }` / `voiceIsolation`
         *    failures on Android WebViews by falling back cleanly to `{ audio: true }`.
         */
        internal val ANDROID_WEBVIEW_AUDIO_SHIM_JS: String = """
            (() => {
              if (window.__agycliAudioShimInstalled) return;
              window.__agycliAudioShimInstalled = true;

              const OrigAC = window.AudioContext || window.webkitAudioContext;
              if (typeof OrigAC === 'function') {
                const origResume = OrigAC.prototype.resume;
                if (typeof origResume === 'function') {
                  OrigAC.prototype.resume = function() {
                    if (this.state === 'running') return Promise.resolve();
                    return Promise.race([
                      origResume.call(this),
                      new Promise((resolve) => setTimeout(resolve, 2500))
                    ]);
                  };
                }

                if (typeof AudioWorklet !== 'undefined' && AudioWorklet.prototype && typeof AudioWorklet.prototype.addModule === 'function') {
                  const origAddModule = AudioWorklet.prototype.addModule;
                  AudioWorklet.prototype.addModule = function(...args) {
                    return Promise.race([
                      origAddModule.apply(this, args),
                      new Promise((_, reject) => setTimeout(() => reject(new Error('AudioWorklet.addModule timed out on Android WebView')), 3500))
                    ]);
                  };
                }

                function PatchedAudioContext(options) {
                  if (options && typeof options === 'object' && 'sinkId' in options) {
                    const cleaned = Object.assign({}, options);
                    delete cleaned.sinkId;
                    try {
                      return new OrigAC(cleaned);
                    } catch (e) {
                      return new OrigAC();
                    }
                  }
                  try {
                    return options !== undefined ? new OrigAC(options) : new OrigAC();
                  } catch (e) {
                    return new OrigAC();
                  }
                }
                PatchedAudioContext.prototype = OrigAC.prototype;
                try { Object.setPrototypeOf(PatchedAudioContext, OrigAC); } catch (e) {}
                window.AudioContext = PatchedAudioContext;
                if (window.webkitAudioContext) {
                  window.webkitAudioContext = PatchedAudioContext;
                }
              }

              if (navigator.mediaDevices && typeof navigator.mediaDevices.getUserMedia === 'function') {
                const origGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
                navigator.mediaDevices.getUserMedia = async function(constraints) {
                  if (constraints && typeof constraints === 'object' && constraints.audio && typeof constraints.audio === 'object') {
                    const sanitized = Object.assign({}, constraints.audio);
                    if (sanitized.deviceId && typeof sanitized.deviceId === 'object' && sanitized.deviceId.exact === 'default') {
                      delete sanitized.deviceId;
                    }
                    if ('voiceIsolation' in sanitized) {
                      delete sanitized.voiceIsolation;
                    }
                    try {
                      return await origGetUserMedia(Object.assign({}, constraints, { audio: sanitized }));
                    } catch (err) {
                      if (err && (err.name === 'NotAllowedError' || err.name === 'SecurityError')) {
                        throw err;
                      }
                      console.warn('[AgyWebUI] Retrying getUserMedia with basic { audio: true } after:', err && err.name, err && err.message);
                      return await origGetUserMedia({ audio: true });
                    }
                  }
                  return await origGetUserMedia(constraints);
                };
              }
            })();
        """.trimIndent()
    }
}
