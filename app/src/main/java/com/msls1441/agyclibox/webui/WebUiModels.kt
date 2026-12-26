package com.msls1441.agyclibox.webui

import java.net.URI

enum class WebUiPhase {
    IDLE,
    STARTING,
    RUNNING,
    ERROR,
}

enum class WebUiErrorKind {
    NONE,
    ROOTFS_NOT_INSTALLED,
    AGY_NOT_INSTALLED,
    HUB_UNSUPPORTED,
    START_TIMEOUT,
    PROCESS_EXITED,
    LAUNCH_FAILED,
}

data class WebUiContainerSessionState(
    val containerId: String,
    val containerName: String,
    val phase: WebUiPhase = WebUiPhase.IDLE,
    val hubUrl: String? = null,
    val port: Int? = null,
    val statusMessage: String = "",
    val errorKind: WebUiErrorKind = WebUiErrorKind.NONE,
    val errorDetail: String? = null,
    val recentLogs: List<String> = emptyList(),
    val startedAtEpochMs: Long = 0L,
    val revision: Long = 0L,
    val userStopped: Boolean = false,
)

data class WebUiUiState(
    val activeContainerId: String? = null,
    val activeContainerName: String = "",
    val isContainerInstalled: Boolean = false,
    val isAgyInstalled: Boolean = false,
    val sessions: Map<String, WebUiContainerSessionState> = emptyMap(),
) {
    val activeSession: WebUiContainerSessionState?
        get() = activeContainerId?.let { sessions[it] }

    val runningContainerCount: Int
        get() = sessions.values.count {
            it.phase == WebUiPhase.RUNNING || it.phase == WebUiPhase.STARTING
        }
}

/**
 * Pure parsing and URL helpers for `agy --hub` WebUI integration.
 */
object WebUiProtocolHelpers {

    private val ANSI_ESCAPE_REGEX = Regex("""\u001B\[[0-9;?]*[a-zA-Z]|\u001B\][^\u0007\u001B]*(?:\u0007|\u001B\\)""")
    private val TOKEN_HUB_URL_REGEX =
        Regex("""https?://(?:localhost|127\.0\.0\.1):\d+/?[^\s"'<>]*#t=[A-Za-z0-9._~-]+""")
    private val FALLBACK_HUB_URL_REGEX =
        Regex("""https?://(?:localhost|127\.0\.0\.1):\d+(?:/[^\s"'<>]*)?""")

    private val REQUIRED_LOOPBACK_NO_PROXY = listOf("localhost", "127.0.0.1", "::1")

    fun stripAnsi(raw: String): String =
        raw.replace(ANSI_ESCAPE_REGEX, "").replace("\r", "")

    /**
     * Extracts the `agy --hub` browser URL from a stdout/stderr line.
     * Prefers URLs carrying the `#t=<token>` fragment emitted by `agy --hub`.
     */
    fun extractHubUrl(rawLine: String): String? {
        val clean = stripAnsi(rawLine).trim()
        if (clean.isEmpty()) return null
        TOKEN_HUB_URL_REGEX.find(clean)?.value?.let { return it }
        if (clean.contains("Open in your browser", ignoreCase = true) ||
            clean.contains("Web UI", ignoreCase = true)
        ) {
            FALLBACK_HUB_URL_REGEX.find(clean)?.value?.let { return it }
        }
        return null
    }

    fun extractPortFromUrl(url: String): Int? =
        runCatching { URI(url).port }.getOrNull()?.takeIf { it in 1..65535 }

    /**
     * Injects `hostTheme=dark|light` before the `#t=<token>` fragment so the embedded
     * Antigravity WebUI matches the app theme from the very first frame (no white flash).
     */
    fun buildThemedUrl(rawHubUrl: String, isDark: Boolean): String {
        val trimmed = rawHubUrl.trim()
        if (trimmed.isEmpty()) return trimmed
        val hashIndex = trimmed.indexOf('#')
        val basePart = if (hashIndex >= 0) trimmed.substring(0, hashIndex) else trimmed
        val fragmentPart = if (hashIndex >= 0) trimmed.substring(hashIndex) else ""
        val themeValue = if (isDark) "dark" else "light"

        val queryIndex = basePart.indexOf('?')
        if (queryIndex < 0) {
            val normalizedBase = if (basePart.endsWith('/')) basePart else "$basePart/"
            return "$normalizedBase?hostTheme=$themeValue$fragmentPart"
        }

        val pathPart = basePart.substring(0, queryIndex)
        val existingQuery = basePart.substring(queryIndex + 1)
        val keptParams = existingQuery.split('&')
            .filter { it.isNotBlank() && !it.startsWith("hostTheme=", ignoreCase = true) }
        val newQuery = (keptParams + "hostTheme=$themeValue").joinToString("&")
        return "$pathPart?$newQuery$fragmentPart"
    }

    /**
     * Determines whether [url] belongs to the local `agy --hub` server and should stay
     * inside the embedded WebView. External links and Google OAuth pages return `false`
     * so they open in the Android system browser instead.
     */
    fun isLocalHubUrl(url: String?, expectedPort: Int?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        if (host != "localhost" && host != "127.0.0.1") return false
        if (expectedPort != null && expectedPort > 0) {
            return uri.port == expectedPort
        }
        return uri.port in 1..65535
    }

    fun ensureLoopbackNoProxy(existingNoProxy: String): String {
        val entries = LinkedHashSet<String>()
        existingNoProxy.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { entries.add(it) }
        REQUIRED_LOOPBACK_NO_PROXY.forEach { required ->
            if (entries.none { it.equals(required, ignoreCase = true) }) {
                entries.add(required)
            }
        }
        return entries.joinToString(",")
    }

    fun detectHubUnsupportedError(logs: List<String>): Boolean {
        val joined = logs.joinToString("\n").lowercase()
        return joined.contains("flag provided but not defined: -hub") ||
            joined.contains("flag provided but not defined: --hub") ||
            joined.contains("unknown flag: --hub") ||
            joined.contains("flag provided but not defined: -hub-port")
    }

    fun detectAgyNotFoundError(logs: List<String>): Boolean {
        val joined = logs.joinToString("\n").lowercase()
        return joined.contains("agy: command not found") ||
            joined.contains("agy: not found") ||
            joined.contains("exec: agy: not found")
    }

    fun buildHubShellCommand(port: Int): List<String> {
        require(port in 1..65535) { "Invalid hub port: $port" }
        return listOf(
            "/bin/bash",
            "--login",
            "-c",
            "exec agy --hub --hub-port $port",
        )
    }

    /**
     * Computes how many pixels to translate the fixed-size WebView upward when the soft
     * keyboard occludes [occludedBottomPx] pixels at the bottom, without ever resizing
     * the WebView viewport or triggering CSS/zoom reflow.
     *
     * - When [focusedBottomPx] is known (`>= 0`), pans only by the exact amount needed to keep
     *   the focused input (plus [comfortMarginPx]) cleanly above the keyboard.
     * - When [focusedBottomPx] is unknown (`null` or `< 0`), pans by [occludedBottomPx] so the
     *   bottom chat composer stays visible above the keyboard.
     */
    fun computeWebUiImePanPx(
        focusedBottomPx: Int?,
        viewportHeightPx: Int,
        occludedBottomPx: Int,
        comfortMarginPx: Int = 24,
    ): Int {
        if (occludedBottomPx <= 0 || viewportHeightPx <= 0) return 0
        if (focusedBottomPx == null || focusedBottomPx < 0) return occludedBottomPx
        val visibleHeightPx = (viewportHeightPx - occludedBottomPx).coerceAtLeast(0)
        val needed = focusedBottomPx + comfortMarginPx.coerceAtLeast(0) - visibleHeightPx
        return needed.coerceIn(0, occludedBottomPx)
    }
}
