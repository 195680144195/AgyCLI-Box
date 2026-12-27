package com.msls1441.agyclibox.terminal

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.net.Uri
import android.os.Build
import com.msls1441.agyclibox.model.ProxyConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.util.zip.ZipInputStream

enum class TerminalFontCategory(val title: String) {
    BUILTIN("默认内置"),
    OPEN_SOURCE("开源编程 / 终端字体（在线下载）"),
    VENDOR("手机厂商字体（在线下载）"),
}

data class TerminalFontSpec(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val category: TerminalFontCategory,
    val downloadUrls: List<String> = emptyList(),
    val isZipArchive: Boolean = false,
    val zipPreferredEntries: List<String> = emptyList(),
    val approximateSizeLabel: String = "",
) {
    val isBuiltIn: Boolean get() = downloadUrls.isEmpty()
}

data class FontDownloadProgress(
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val statusText: String = "",
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Manages terminal typography paired with the enhanced [com.termux.view.TerminalRenderer]:
 * - Ships ONLY one lightweight base asset (`fonts/JetBrainsMono-Regular.ttf`, ~267 KB, 1.32em line height)
 * - Uses Android 10+ [Typeface.CustomFallbackBuilder] to bind read-only `/system/fonts/NotoSansCJK-Regular.ttc`
 *   (`ttcIndex = 2`, Simplified Chinese) and system symbol fonts so third-party HyperOS/MIUI system theme fonts
 *   cannot hijack terminal glyph rendering.
 * - Downloads open-source & phone-vendor fonts on demand into `filesDir/terminal-fonts/` (never bundled in APK).
 * - Supports importing any local `.ttf` / `.otf` / `.ttc` font file via Android SAF.
 */
object TerminalFontManager {

    const val ID_BUILTIN_DEFAULT = "builtin_default"
    const val ID_CUSTOM_LOCAL = "custom_local"
    private const val MAX_IMPORT_FONT_BYTES = 32L * 1024L * 1024L
    const val BUILTIN_FONT_ASSET = "fonts/JetBrainsMono-Regular.ttf"

    val PRESETS: List<TerminalFontSpec> = listOf(
        TerminalFontSpec(
            id = ID_BUILTIN_DEFAULT,
            displayName = "默认终端字体 (JetBrains Mono)",
            subtitle = "1.32em 舒适行高 + 1:1 居中防拉扁渲染 + 显式绑定原版 NotoSansCJK",
            category = TerminalFontCategory.BUILTIN,
            approximateSizeLabel = "已内置",
        ),
        TerminalFontSpec(
            id = "fira_code",
            displayName = "Fira Code",
            subtitle = "广受欢迎的清晰编程等宽字体",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/firacode/FiraCode%5Bwght%5D.ttf",
                "https://raw.githubusercontent.com/google/fonts/main/ofl/firacode/FiraCode%5Bwght%5D.ttf",
            ),
            approximateSizeLabel = "260 KB",
        ),
        TerminalFontSpec(
            id = "cascadia_mono",
            displayName = "Cascadia Mono",
            subtitle = "微软 Windows Terminal 官方等宽字体",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/cascadiamono/CascadiaMono%5Bwght%5D.ttf",
                "https://raw.githubusercontent.com/google/fonts/main/ofl/cascadiamono/CascadiaMono%5Bwght%5D.ttf",
            ),
            approximateSizeLabel = "700 KB",
        ),
        TerminalFontSpec(
            id = "maple_mono",
            displayName = "Maple Mono",
            subtitle = "圆润耐看的现代编程等宽字体",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://github.com/subframe7536/maple-font/releases/latest/download/MapleMono-TTF.zip",
            ),
            isZipArchive = true,
            zipPreferredEntries = listOf("MapleMono-Regular.ttf"),
            approximateSizeLabel = "1.8 MB",
        ),
        TerminalFontSpec(
            id = "source_code_pro",
            displayName = "Source Code Pro",
            subtitle = "Adobe 开源经典编程等宽字体",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/sourcecodepro/SourceCodePro%5Bwght%5D.ttf",
                "https://raw.githubusercontent.com/google/fonts/main/ofl/sourcecodepro/SourceCodePro%5Bwght%5D.ttf",
            ),
            approximateSizeLabel = "210 KB",
        ),
        TerminalFontSpec(
            id = "ubuntu_mono",
            displayName = "Ubuntu Mono (紧凑窄宽)",
            subtitle = "0.50em 窄列宽等宽字体，单行可容纳更多列（已自动补足舒适行高）",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://cdn.jsdelivr.net/gh/google/fonts@main/ufl/ubuntumono/UbuntuMono-Regular.ttf",
                "https://raw.githubusercontent.com/google/fonts/main/ufl/ubuntumono/UbuntuMono-Regular.ttf",
            ),
            approximateSizeLabel = "200 KB",
        ),
        TerminalFontSpec(
            id = "inconsolata",
            displayName = "Inconsolata (紧凑)",
            subtitle = "0.50em 纤细紧凑终端字体，单屏显示列数更多",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/inconsolata/Inconsolata%5Bwdth%2Cwght%5D.ttf",
                "https://raw.githubusercontent.com/google/fonts/main/ofl/inconsolata/Inconsolata%5Bwdth%2Cwght%5D.ttf",
            ),
            approximateSizeLabel = "340 KB",
        ),
        TerminalFontSpec(
            id = "iosevka_term_nf",
            displayName = "Iosevka Term Nerd Font",
            subtitle = "0.50em 严格 1:2 比例 + 完整 Nerd Font 终端图标与方框字符",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://cdn.jsdelivr.net/gh/ryanoasis/nerd-fonts@v3.3.0/patched-fonts/IosevkaTerm/IosevkaTermNerdFontMono-Regular.ttf",
                "https://raw.githubusercontent.com/ryanoasis/nerd-fonts/master/patched-fonts/IosevkaTerm/IosevkaTermNerdFontMono-Regular.ttf",
            ),
            approximateSizeLabel = "13 MB",
        ),
        TerminalFontSpec(
            id = "lxgw_wenkai_mono",
            displayName = "霞鹜文楷等宽精简版",
            subtitle = "内置完整简体中文的清爽楷体等宽字体",
            category = TerminalFontCategory.OPEN_SOURCE,
            downloadUrls = listOf(
                "https://github.com/lxgw/LxgwWenKai-Lite/releases/latest/download/LXGWWenKaiMonoLite-Regular.ttf",
            ),
            approximateSizeLabel = "13.6 MB",
        ),
        TerminalFontSpec(
            id = "misans",
            displayName = "小米 MiSans",
            subtitle = "Xiaomi HyperOS 官方字体（在线下载官方包并自动提取 Regular）",
            category = TerminalFontCategory.VENDOR,
            downloadUrls = listOf(
                "https://cdn.cnbj1.fds.api.mi-img.com/vipmlmodel/font/MiSans/MiSans.zip",
                "https://hyperos.mi.com/font-download/MiSans.zip",
            ),
            isZipArchive = true,
            zipPreferredEntries = listOf("MiSans-Regular.ttf", "MiSans-Normal.ttf"),
            approximateSizeLabel = "51 MB 包",
        ),
        TerminalFontSpec(
            id = "harmonyos_sans",
            displayName = "华为 HarmonyOS Sans SC",
            subtitle = "华为鸿蒙官方简体字体（在线下载官方包并自动提取 Regular）",
            category = TerminalFontCategory.VENDOR,
            downloadUrls = listOf(
                "https://developer.huawei.com/images/download/general/HarmonyOS-Sans.zip",
            ),
            isZipArchive = true,
            zipPreferredEntries = listOf("HarmonyOS_Sans_SC_Regular.ttf", "HarmonyOS_Sans_Regular.ttf"),
            approximateSizeLabel = "50 MB 包",
        ),
        TerminalFontSpec(
            id = "oppo_sans",
            displayName = "OPPO Sans",
            subtitle = "OPPO 官方无衬线字体（直接下载单文件）",
            category = TerminalFontCategory.VENDOR,
            downloadUrls = listOf(
                "https://code.oppo.com/content/dam/oppo/common/fonts/font2/new-font/OPPOSansOS2-5000-Regular.ttf",
            ),
            approximateSizeLabel = "1.3 MB",
        ),
    )

    private val lock = Any()

    @Volatile
    private var cachedKey: String? = null

    @Volatile
    private var cachedTypeface: Typeface? = null

    fun fontsDir(filesDir: File): File = File(filesDir, "terminal-fonts")

    fun findSpec(fontId: String): TerminalFontSpec? =
        PRESETS.firstOrNull { it.id == fontId }

    fun resolveDisplayName(fontId: String, customFontName: String): String = when (fontId) {
        ID_CUSTOM_LOCAL -> if (customFontName.isNotBlank()) "本地字体 · $customFontName" else "本地导入字体"
        else -> findSpec(fontId)?.displayName ?: PRESETS.first().displayName
    }

    fun fontFileForId(filesDir: File, fontId: String): File {
        val dir = fontsDir(filesDir)
        if (fontId == ID_CUSTOM_LOCAL) {
            return listOf("custom-local.ttf", "custom-local.otf", "custom-local.ttc")
                .map { File(dir, it) }
                .firstOrNull { it.exists() && it.length() > 1024L }
                ?: File(dir, "custom-local.ttf")
        }
        return File(dir, "$fontId.ttf")
    }

    fun isFontAvailableLocally(filesDir: File, fontId: String): Boolean {
        if (fontId == ID_BUILTIN_DEFAULT) return true
        val file = fontFileForId(filesDir, fontId)
        return file.exists() && file.isFile && file.length() > 1024L
    }

    fun invalidateCache() {
        synchronized(lock) {
            cachedKey = null
            cachedTypeface = null
        }
    }

    fun clearDownloadedFonts(filesDir: File): Boolean {
        val dir = fontsDir(filesDir)
        invalidateCache()
        if (!dir.exists()) return true
        var ok = true
        dir.listFiles()?.forEach { f ->
            if (!f.delete()) ok = false
        }
        return ok
    }

    fun totalDownloadedFontsBytes(filesDir: File): Long {
        val dir = fontsDir(filesDir)
        if (!dir.isDirectory) return 0L
        return dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    /**
     * Validates that a file begins with a known TrueType / OpenType / TTC header magic.
     */
    fun hasValidFontHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 1024L) return false
        val header = ByteArray(4)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0)
        if (read < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        val isTrueType = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val tag = String(header, Charsets.US_ASCII)
        return isTrueType || tag == "OTTO" || tag == "true" || tag == "ttcf"
    }

    /**
     * Builds a Scheme-B [Typeface] that isolates terminal rendering from OEM system theme fonts:
     * primary chosen font -> read-only `/system/fonts/NotoSansCJK-Regular.ttc` (`ttcIndex = 2`)
     * -> system symbol fallback -> monospace.
     */
    fun loadTerminalTypeface(context: Context, fontId: String): Typeface {
        val externalFile = if (fontId != ID_BUILTIN_DEFAULT) {
            fontFileForId(context.filesDir, fontId).takeIf { it.exists() && it.length() > 1024L }
        } else {
            null
        }
        val key = if (externalFile != null) {
            "$fontId:${externalFile.absolutePath}:${externalFile.lastModified()}:${externalFile.length()}"
        } else {
            ID_BUILTIN_DEFAULT
        }
        cachedTypeface?.let { existing ->
            if (cachedKey == key) return existing
        }
        return synchronized(lock) {
            if (cachedKey == key && cachedTypeface != null) {
                return@synchronized cachedTypeface!!
            }
            val built = buildTypefaceInternal(context, externalFile)
            cachedKey = key
            cachedTypeface = built
            built
        }
    }

    private fun buildTypefaceInternal(context: Context, externalFontFile: File?): Typeface {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val builtApi29 = runCatching {
                val primaryFont = if (externalFontFile != null) {
                    Font.Builder(externalFontFile).build()
                } else {
                    Font.Builder(context.assets, BUILTIN_FONT_ASSET).build()
                }
                val builder = Typeface.CustomFallbackBuilder(FontFamily.Builder(primaryFont).build())

                // Bind read-only /system/fonts/NotoSansCJK-Regular.ttc (Simplified Chinese index=2)
                // directly so third-party HyperOS/MIUI theme fonts cannot distort CJK glyph widths.
                val notoCjk = File("/system/fonts/NotoSansCJK-Regular.ttc")
                if (notoCjk.exists() && notoCjk.canRead()) {
                    runCatching {
                        val cjkFont = Font.Builder(notoCjk).setTtcIndex(2).build()
                        builder.addCustomFallback(FontFamily.Builder(cjkFont).build())
                    }.onFailure {
                        runCatching {
                            val cjkFont0 = Font.Builder(notoCjk).setTtcIndex(0).build()
                            builder.addCustomFallback(FontFamily.Builder(cjkFont0).build())
                        }
                    }
                }

                // Bind standard AOSP symbol fonts for crisp box-drawing & Braille spinners.
                for (symPath in listOf(
                    "/system/fonts/NotoSansSymbols-Regular-Subsetted.ttf",
                    "/system/fonts/NotoSansSymbols-Regular-Subsetted2.ttf",
                )) {
                    val symFile = File(symPath)
                    if (symFile.exists() && symFile.canRead()) {
                        runCatching {
                            val symFont = Font.Builder(symFile).build()
                            builder.addCustomFallback(FontFamily.Builder(symFont).build())
                        }
                    }
                }

                builder.setSystemFallback("monospace").build()
            }.getOrNull()
            if (builtApi29 != null) return builtApi29
        }

        if (externalFontFile != null) {
            runCatching { return Typeface.createFromFile(externalFontFile) }
        }
        return runCatching {
            Typeface.createFromAsset(context.assets, BUILTIN_FONT_ASSET)
        }.getOrElse {
            Typeface.MONOSPACE
        }
    }

    /**
     * Downloads a preset font online (supporting proxy, redirects, and optional ZIP extraction)
     * into `filesDir/terminal-fonts/<id>.ttf`.
     */
    suspend fun downloadFont(
        context: Context,
        spec: TerminalFontSpec,
        proxyConfig: ProxyConfig,
        onProgress: (FontDownloadProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (spec.isBuiltIn || spec.downloadUrls.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("该字体无需下载"))
        }

        val dir = fontsDir(context.filesDir).apply { mkdirs() }
        val targetFile = File(dir, "${spec.id}.ttf")
        val tmpDownload = File(dir, ".${spec.id}.download.tmp")
        val tmpExtracted = File(dir, ".${spec.id}.extract.tmp")

        var lastErr: Throwable? = null
        try {
            for ((idx, urlStr) in spec.downloadUrls.withIndex()) {
                tmpDownload.delete()
                tmpExtracted.delete()
                try {
                    onProgress(
                        FontDownloadProgress(
                            statusText = if (idx == 0) "正在连接下载 ${spec.displayName}..." else "主源失败，切换备用源下载...",
                        ),
                    )
                    downloadToFile(urlStr, tmpDownload, proxyConfig) { read, total ->
                        val mb = read / (1024f * 1024f)
                        val label = if (total > 0L) {
                            val totalMb = total / (1024f * 1024f)
                            String.format(java.util.Locale.US, "正在下载 %.2f / %.2f MB...", mb, totalMb)
                        } else {
                            String.format(java.util.Locale.US, "正在下载 %.2f MB...", mb)
                        }
                        onProgress(FontDownloadProgress(read, total, label))
                    }

                    val candidate = if (spec.isZipArchive) {
                        onProgress(FontDownloadProgress(1L, 1L, "正在解压提取 Regular 字体文件..."))
                        extractRegularFontFromZip(tmpDownload, tmpExtracted, spec.zipPreferredEntries)
                        tmpExtracted
                    } else {
                        tmpDownload
                    }

                    if (!hasValidFontHeader(candidate)) {
                        throw IllegalStateException("下载的文件不是有效的 TTF/OTF 字体文件")
                    }
                    // Verify Android can actually parse the font before committing
                    runCatching { Typeface.createFromFile(candidate) }
                        .getOrElse { throw IllegalStateException("字体解析失败：${it.message}") }

                    if (targetFile.exists()) targetFile.delete()
                    if (!candidate.renameTo(targetFile)) {
                        candidate.copyTo(targetFile, overwrite = true)
                    }
                    invalidateCache()
                    return@withContext Result.success(targetFile)
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    lastErr = t
                }
            }
            Result.failure(lastErr ?: IllegalStateException("字体下载失败，请检查网络或代理设置"))
        } finally {
            tmpDownload.delete()
            tmpExtracted.delete()
        }
    }

    /**
     * Imports a user-selected local `.ttf` / `.otf` / `.ttc` font file via SAF into app storage.
     */
    suspend fun importLocalFont(
        context: Context,
        sourceUri: Uri,
        displayName: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val dir = fontsDir(context.filesDir).apply { mkdirs() }
        val lower = displayName.lowercase()
        val ext = when {
            lower.endsWith(".otf") -> "otf"
            lower.endsWith(".ttc") -> "ttc"
            else -> "ttf"
        }
        val tmpFile = File(dir, ".custom-local.import.tmp")
        val targetFile = File(dir, "custom-local.$ext")
        try {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: return@withContext Result.failure(IllegalStateException("无法读取所选字体文件"))
            input.use { src ->
                FileOutputStream(tmpFile).use { out ->
                    val buf = ByteArray(32 * 1024)
                    var totalCopied = 0L
                    while (true) {
                        val n = src.read(buf)
                        if (n <= 0) break
                        totalCopied += n
                        if (totalCopied > MAX_IMPORT_FONT_BYTES) {
                            return@withContext Result.failure(IllegalArgumentException("字体文件超过 32 MB 限制"))
                        }
                        out.write(buf, 0, n)
                    }
                }
            }
            if (!hasValidFontHeader(tmpFile)) {
                return@withContext Result.failure(IllegalArgumentException("所选文件不是有效的 .ttf / .otf / .ttc 字体文件"))
            }
            runCatching { Typeface.createFromFile(tmpFile) }
                .getOrElse { return@withContext Result.failure(IllegalArgumentException("系统无法加载此字体：${it.message}")) }

            listOf("custom-local.ttf", "custom-local.otf", "custom-local.ttc").forEach { old ->
                File(dir, old).delete()
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
            }
            invalidateCache()
            val cleanName = displayName.substringBeforeLast('.').ifBlank { displayName }
            Result.success(cleanName)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            tmpFile.delete()
        }
    }

    /**
     * Extracts the best matching Regular `.ttf` / `.otf` entry from a vendor/open-source ZIP archive,
     * strictly skipping macOS `__MACOSX/` and `._*` AppleDouble metadata entries.
     */
    fun extractRegularFontFromZip(
        zipFile: File,
        destFile: File,
        preferredFileNames: List<String>,
    ) {
        val preferredLower = preferredFileNames.map { it.lowercase() }
        var matchedEntryName: String? = null
        var bestScore = Int.MIN_VALUE

        ZipInputStream(FileInputStream(zipFile).buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val fullName = entry.name.replace('\\', '/')
                    val baseName = fullName.substringAfterLast('/')
                    val baseLower = baseName.lowercase()
                    val isMacJunk = fullName.contains("__MACOSX/") || baseName.startsWith("._")
                    val isFont = baseLower.endsWith(".ttf") || baseLower.endsWith(".otf")
                    if (!isMacJunk && isFont) {
                        val score = scoreZipFontEntry(fullName, baseLower, preferredLower)
                        if (score > bestScore) {
                            bestScore = score
                            matchedEntryName = entry.name
                        }
                    }
                }
                entry = zis.nextEntry
            }
        }

        val chosen = matchedEntryName
            ?: throw IllegalStateException("压缩包中未找到可用的 .ttf / .otf 字体文件")

        ZipInputStream(FileInputStream(zipFile).buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == chosen) {
                    FileOutputStream(destFile).use { out ->
                        zis.copyTo(out, bufferSize = 32 * 1024)
                    }
                    return
                }
                entry = zis.nextEntry
            }
        }
        throw IllegalStateException("无法提取字体文件：$chosen")
    }

    private fun scoreZipFontEntry(
        fullName: String,
        baseLower: String,
        preferredLower: List<String>,
    ): Int {
        val prefIdx = preferredLower.indexOf(baseLower)
        if (prefIdx >= 0) return 1000 - prefIdx * 10
        var score = 0
        if (baseLower.endsWith(".ttf")) score += 20
        if (baseLower.contains("regular")) score += 50
        if (baseLower.contains("_sc_") || baseLower.contains("-sc-") || fullName.contains("_SC/")) score += 40
        if (baseLower.contains("italic") || baseLower.contains("bold") || baseLower.contains("light") ||
            baseLower.contains("thin") || baseLower.contains("heavy") || baseLower.contains("condensed") ||
            baseLower.contains("arabic") || baseLower.contains("thai")
        ) {
            score -= 60
        }
        return score
    }

    private suspend fun downloadToFile(
        urlString: String,
        dest: File,
        proxyConfig: ProxyConfig,
        onProgress: (Long, Long) -> Unit,
    ) {
        var currentUrl = urlString
        var redirects = 0
        while (redirects < 8) {
            currentCoroutineContext().ensureActive()
            val url = URL(currentUrl)
            val proxy = resolveProxy(proxyConfig, url)
            val conn = (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 20_000
            conn.readTimeout = 45_000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AgyCLI-Box")
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("HTTP $code 缺少重定向地址")
                    val nextUrl = URL(url, loc)
                    val nextProto = nextUrl.protocol.lowercase()
                    if (nextProto != "http" && nextProto != "https") {
                        throw SecurityException("不支持的重定向协议：$nextProto")
                    }
                    if (url.protocol.equals("https", ignoreCase = true) && nextProto == "http") {
                        throw SecurityException("已拦截 HTTPS 到 HTTP 的不安全降级重定向")
                    }
                    currentUrl = nextUrl.toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code (${conn.responseMessage ?: "Error"})")
                }
                val total = conn.contentLengthLong
                var readTotal = 0L
                var lastEmitMs = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(dest).use { output ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            readTotal += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 150L) {
                                lastEmitMs = now
                                onProgress(readTotal, total)
                            }
                        }
                    }
                }
                onProgress(readTotal, total)
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("下载重定向次数过多")
    }

    private fun resolveProxy(proxyConfig: ProxyConfig, url: URL): Proxy? {
        if (!proxyConfig.enabled) return null
        val host = url.host.lowercase()
        val bypassed = proxyConfig.noProxy.split(',')
            .map { it.trim().lowercase().removePrefix("*.").removePrefix(".") }
            .filter { it.isNotEmpty() }
            .any { rule -> rule == "*" || host == rule || host.endsWith(".$rule") }
        if (bypassed) return Proxy.NO_PROXY
        val raw = if (url.protocol.equals("http", ignoreCase = true)) {
            proxyConfig.httpProxy.trim().ifEmpty { proxyConfig.httpsProxy.trim() }.ifEmpty { proxyConfig.socksProxy.trim() }
        } else {
            proxyConfig.httpsProxy.trim().ifEmpty { proxyConfig.httpProxy.trim() }.ifEmpty { proxyConfig.socksProxy.trim() }
        }
        if (raw.isEmpty()) return null
        return runCatching {
            val uri = URI(if (raw.contains("://")) raw else "http://$raw")
            val h = uri.host ?: return null
            val isSocks = uri.scheme?.lowercase()?.startsWith("socks") == true
            val port = if (uri.port > 0) uri.port else 7890
            Proxy(if (isSocks) Proxy.Type.SOCKS else Proxy.Type.HTTP, InetSocketAddress(h, port))
        }.getOrNull()
    }
}
