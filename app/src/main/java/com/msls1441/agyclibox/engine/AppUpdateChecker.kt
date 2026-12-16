package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ProxyConfig
import com.msls1441.agyclibox.model.UpdateChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList(),
) : Comparable<SemVer> {

    val isPrerelease: Boolean get() = preRelease.isNotEmpty()

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        // Stable release has higher precedence than pre-release of the same core version.
        if (preRelease.isEmpty() && other.preRelease.isEmpty()) return 0
        if (preRelease.isEmpty()) return 1
        if (other.preRelease.isEmpty()) return -1

        val maxLen = maxOf(preRelease.size, other.preRelease.size)
        for (i in 0 until maxLen) {
            if (i >= preRelease.size) return -1
            if (i >= other.preRelease.size) return 1
            val a = preRelease[i]
            val b = other.preRelease[i]
            if (a == b) continue
            val aNum = a.toLongOrNull()
            val bNum = b.toLongOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers have lower precedence than non-numeric per SemVer 2.0
                bNum != null -> 1
                else -> a.compareTo(b, ignoreCase = true)
            }
        }
        return 0
    }

    companion object {
        fun parse(raw: String): SemVer? {
            val cleaned = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('+')
                .trim()
            if (cleaned.isEmpty()) return null

            val dashIdx = cleaned.indexOf('-')
            val corePart = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
            val prePart = if (dashIdx >= 0) cleaned.substring(dashIdx + 1) else ""

            val nums = corePart.split('.')
            if (nums.isEmpty() || nums.size > 3) return null
            val major = nums[0].toIntOrNull() ?: return null
            val minor = nums.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = nums.getOrNull(2)?.toIntOrNull() ?: 0
            val pre = if (prePart.isBlank()) {
                emptyList()
            } else {
                prePart.split('.', '-').filter { it.isNotBlank() }
            }
            return SemVer(major, minor, patch, pre)
        }
    }
}

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val body: String,
    val isPrerelease: Boolean,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String,
)

sealed class UpdateCheckOutcome {
    data class UpdateAvailable(
        val currentVersion: String,
        val channel: UpdateChannel,
        val release: ReleaseInfo,
    ) : UpdateCheckOutcome()

    data class UpToDate(
        val currentVersion: String,
        val channel: UpdateChannel,
        val latestTag: String?,
    ) : UpdateCheckOutcome()
}

/**
 * Checks GitHub Releases for AgyCLI Box updates supporting both Stable and Beta release channels.
 */
object AppUpdateChecker {

    const val GITHUB_OWNER = "195680144195"
    const val GITHUB_REPO = "AgyCLI-Box"
    const val GITHUB_REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val GITHUB_RELEASES_URL = "$GITHUB_REPO_URL/releases"
    private const val RELEASES_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=25"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(
        currentVersion: String,
        channel: UpdateChannel,
        proxyConfig: ProxyConfig = ProxyConfig(),
    ): Result<UpdateCheckOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = fetchReleasesJson(currentVersion, proxyConfig)
            val releases = parseReleasesJson(raw)
            selectBestUpdate(releases, currentVersion, channel)
        }
    }

    fun parseReleasesJson(rawJson: String): List<ReleaseInfo> {
        val array = json.parseToJsonElement(rawJson).jsonArray
        return array.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            if (obj["draft"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null

            val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (tag.isEmpty()) return@mapNotNull null
            val prereleaseFlag = obj["prerelease"]?.jsonPrimitive?.booleanOrNull == true
            val versionName = tag.removePrefix("v").removePrefix("V")
            val parsedSemVer = SemVer.parse(tag)
            val isPrerelease = prereleaseFlag || parsedSemVer?.isPrerelease == true

            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifEmpty { tag }
            val body = obj["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifEmpty { "$GITHUB_RELEASES_URL/tag/$tag" }
            val publishedAt = obj["published_at"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

            val assets = (obj["assets"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            val apkAsset = assets.firstOrNull { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                name.endsWith(".apk", ignoreCase = true)
            }
            val apkUrl = apkAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
            val apkName = apkAsset?.get("name")?.jsonPrimitive?.contentOrNull
            val apkSize = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L

            ReleaseInfo(
                tagName = tag,
                versionName = versionName,
                title = title,
                body = body,
                isPrerelease = isPrerelease,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkFileName = apkName,
                apkSizeBytes = apkSize,
                publishedAt = publishedAt,
            )
        }
    }

    fun selectBestUpdate(
        releases: List<ReleaseInfo>,
        currentVersion: String,
        channel: UpdateChannel,
    ): UpdateCheckOutcome {
        val candidates = when (channel) {
            UpdateChannel.STABLE -> releases.filterNot { it.isPrerelease }
            UpdateChannel.BETA -> releases
        }
        if (candidates.isEmpty()) {
            return UpdateCheckOutcome.UpToDate(
                currentVersion = currentVersion,
                channel = channel,
                latestTag = null,
            )
        }

        val best = candidates.maxWithOrNull { a, b ->
            val va = SemVer.parse(a.tagName)
            val vb = SemVer.parse(b.tagName)
            when {
                va != null && vb != null -> va.compareTo(vb)
                va != null -> 1
                vb != null -> -1
                else -> a.publishedAt.compareTo(b.publishedAt)
            }
        } ?: candidates.first()

        val currentVer = SemVer.parse(currentVersion)
        val remoteVer = SemVer.parse(best.tagName)
        val isNewer = when {
            currentVer != null && remoteVer != null -> remoteVer > currentVer
            else -> best.versionName != currentVersion.removePrefix("v").removePrefix("V")
        }

        return if (isNewer) {
            UpdateCheckOutcome.UpdateAvailable(
                currentVersion = currentVersion,
                channel = channel,
                release = best,
            )
        } else {
            UpdateCheckOutcome.UpToDate(
                currentVersion = currentVersion,
                channel = channel,
                latestTag = best.tagName,
            )
        }
    }

    private fun fetchReleasesJson(currentVersion: String, proxyConfig: ProxyConfig): String {
        val url = URL(RELEASES_API_URL)
        val proxy = resolveProxy(proxyConfig, url)
        val conn = (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 12_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("User-Agent", "AgyCLIBox/$currentVersion")
            val code = conn.responseCode
            if (code == 403) {
                throw IllegalStateException("GitHub API 请求频率受限（HTTP 403），请稍后再试或开启代理")
            }
            if (code !in 200..299) {
                throw IllegalStateException("检查更新失败（HTTP $code）")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveProxy(proxyConfig: ProxyConfig, targetUrl: URL): Proxy? {
        if (!proxyConfig.enabled) return null
        val host = targetUrl.host.lowercase()
        if (proxyConfig.noProxy.isNotBlank()) {
            val bypassed = proxyConfig.noProxy.split(',')
                .map { it.trim().lowercase().removePrefix(".") }
                .filter { it.isNotEmpty() }
                .any { rule -> rule == "*" || host == rule || host.endsWith(".$rule") }
            if (bypassed) return null
        }
        val raw = proxyConfig.httpsProxy.trim()
            .ifEmpty { proxyConfig.httpProxy.trim() }
            .ifEmpty { proxyConfig.socksProxy.trim() }
        if (raw.isEmpty()) return null
        return runCatching {
            val uri = URI(if (raw.contains("://")) raw else "http://$raw")
            val pHost = uri.host ?: return null
            val scheme = uri.scheme?.lowercase() ?: "http"
            val port = if (uri.port > 0) uri.port else 7890
            val type = if (scheme.startsWith("socks")) Proxy.Type.SOCKS else Proxy.Type.HTTP
            Proxy(type, InetSocketAddress(pHost, port))
        }.getOrNull()
    }
}
