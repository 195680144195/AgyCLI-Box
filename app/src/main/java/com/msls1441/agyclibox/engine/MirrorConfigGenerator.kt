package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MirrorSource
import java.net.URI

/**
 * Generates Ubuntu 24.04 LTS (noble) APT mirror configurations using the native
 * deb822 format (`/etc/apt/sources.list.d/ubuntu.sources`) and cleans duplicate
 * Ubuntu `noble*` entries from legacy `/etc/apt/sources.list` while preserving
 * user-added third-party repositories.
 */
object MirrorConfigGenerator {

    const val DEFAULT_SUITE = "noble"
    const val KEYRING_PATH = "/usr/share/keyrings/ubuntu-archive-keyring.gpg"
    const val LEGACY_SOURCES_PLACEHOLDER =
        "# Ubuntu 24.04 (noble) sources are managed via /etc/apt/sources.list.d/ubuntu.sources by AgyCLI Box.\n" +
            "# Add any third-party APT repositories below if needed.\n"

    private val SAFE_SUITE_REGEX = Regex("^[a-z0-9][a-z0-9-]{0,31}$")

    fun normalizeMirrorUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return MirrorSource.UBUNTU_OFFICIAL.aptBaseUrl
        // Reject newlines, whitespace, control characters, and non-http(s) schemes to prevent deb822 injection.
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
            return MirrorSource.UBUNTU_OFFICIAL.aptBaseUrl
        }
        val parsed = runCatching { URI(trimmed) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        val host = parsed?.host
        if (parsed == null || (scheme != "http" && scheme != "https") || host.isNullOrBlank()) {
            return MirrorSource.UBUNTU_OFFICIAL.aptBaseUrl
        }
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun sanitizeSuite(rawSuite: String): String {
        val trimmed = rawSuite.trim().lowercase()
        return if (SAFE_SUITE_REGEX.matches(trimmed)) trimmed else DEFAULT_SUITE
    }

    fun resolveMirrorUrl(mirrorSource: MirrorSource, customMirrorUrl: String = ""): String =
        normalizeMirrorUrl(mirrorSource.resolveAptBaseUrl(customMirrorUrl))

    fun resolveMirrorUrl(container: ContainerConfig): String =
        normalizeMirrorUrl(container.effectiveAptMirrorUrl())

    fun generateDeb822UbuntuSources(
        mirrorUrl: String,
        suite: String = DEFAULT_SUITE,
    ): String {
        val uri = normalizeMirrorUrl(mirrorUrl)
        val safeSuite = sanitizeSuite(suite)
        return buildString {
            appendLine("Types: deb")
            appendLine("URIs: $uri")
            appendLine("Suites: $safeSuite $safeSuite-updates $safeSuite-backports")
            appendLine("Components: main restricted universe multiverse")
            appendLine("Signed-By: $KEYRING_PATH")
            appendLine()
            appendLine("Types: deb")
            appendLine("URIs: $uri")
            appendLine("Suites: $safeSuite-security")
            appendLine("Components: main restricted universe multiverse")
            append("Signed-By: $KEYRING_PATH")
        }
    }

    fun generateLegacySourcesList(
        mirrorUrl: String,
        suite: String = DEFAULT_SUITE,
    ): String {
        val uri = normalizeMirrorUrl(mirrorUrl)
        val safeSuite = sanitizeSuite(suite)
        return buildString {
            appendLine("deb $uri $safeSuite main restricted universe multiverse")
            appendLine("deb $uri $safeSuite-updates main restricted universe multiverse")
            appendLine("deb $uri $safeSuite-backports main restricted universe multiverse")
            append("deb $uri $safeSuite-security main restricted universe multiverse")
        }
    }

    /**
     * Strips duplicate Ubuntu `noble*` entries from legacy `/etc/apt/sources.list`
     * (since `/etc/apt/sources.list.d/ubuntu.sources` is the single authoritative source
     * on Ubuntu 24.04) while preserving any user-added third-party APT repositories.
     */
    fun stripDuplicateUbuntuSourcesFromLegacyList(
        existingContent: String,
        mirrorUrl: String = "",
        suite: String = DEFAULT_SUITE,
    ): String {
        val normalizedMirror = mirrorUrl.trim().trimEnd('/').lowercase()
        val knownMirrorPrefixes = buildList {
            if (normalizedMirror.isNotEmpty()) add(normalizedMirror)
            MirrorSource.entries
                .map { it.aptBaseUrl.trim().trimEnd('/').lowercase() }
                .filter { it.isNotEmpty() }
                .forEach { add(it) }
        }.distinct()

        val debLineRegex = Regex(
            """^\s*deb(?:-src)?\s+(?:\[[^\]]*\]\s+)?(\S+)\s+(\S+)(?:\s+(.*))?$""",
        )
        val ubuntuSuites = setOf(
            suite,
            "$suite-updates",
            "$suite-backports",
            "$suite-security",
            "$suite-proposed",
        )

        fun isDuplicateUbuntuLine(line: String): Boolean {
            val match = debLineRegex.matchEntire(line) ?: return false
            val lineUri = match.groupValues[1].trim().trimEnd('/').lowercase()
            val lineSuite = match.groupValues[2].trim().lowercase()
            if (lineSuite !in ubuntuSuites) return false
            if (knownMirrorPrefixes.any { prefix -> lineUri == prefix || lineUri.startsWith("$prefix/") }) {
                return true
            }
            if (lineUri.contains("/ubuntu-ports")) return true
            val host = runCatching { java.net.URI(lineUri).host?.lowercase().orEmpty() }.getOrDefault("")
            return host == "ports.ubuntu.com" ||
                host == "archive.ubuntu.com" ||
                host == "security.ubuntu.com" ||
                host.endsWith(".ubuntu.com")
        }

        val keptLines = existingContent.lineSequence()
            .filterNot { isDuplicateUbuntuLine(it) }
            .toList()

        val hasActiveThirdParty = keptLines.any { line ->
            val trimmed = line.trim()
            trimmed.isNotEmpty() && !trimmed.startsWith("#")
        }
        if (!hasActiveThirdParty) {
            return LEGACY_SOURCES_PLACEHOLDER
        }

        val body = keptLines.joinToString("\n").trim()
        return buildString {
            if (!body.contains("ubuntu.sources")) {
                append(LEGACY_SOURCES_PLACEHOLDER)
            }
            append(body)
            append('\n')
        }
    }

    private val UBUNTU_BASE_REGEX = Regex("""ubuntu-base-24\.04(?:\.([0-9]+))?-base-arm64\.tar\.gz""")

    fun resolveUbuntuBaseArchiveFromHtml(indexUrl: String, html: String): String? {
        val best = UBUNTU_BASE_REGEX.findAll(html)
            .map { match ->
                val patch = match.groupValues[1].toIntOrNull() ?: 0
                match.value to patch
            }
            .maxByOrNull { it.second }
            ?: return null
        return "${indexUrl.trimEnd('/')}/${best.first}"
    }

    fun candidateRootfsUrls(container: ContainerConfig): List<String> {
        val ordered = LinkedHashSet<String>()
        ordered.addAll(container.mirrorSource.rootfsCandidateUrls)
        ordered.addAll(MirrorSource.TUNA.rootfsCandidateUrls)
        ordered.addAll(MirrorSource.USTC.rootfsCandidateUrls)
        ordered.addAll(MirrorSource.ALIYUN.rootfsCandidateUrls)
        ordered.addAll(MirrorSource.HUAWEI.rootfsCandidateUrls)
        ordered.addAll(MirrorSource.UBUNTU_OFFICIAL.rootfsCandidateUrls)
        return ordered.toList()
    }
}
