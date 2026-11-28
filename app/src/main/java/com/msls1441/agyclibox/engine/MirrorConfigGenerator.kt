package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MirrorSource

/**
 * Generates Ubuntu 24.04 LTS (noble) APT mirror configurations in both
 * deb822 (/etc/apt/sources.list.d/ubuntu.sources) and legacy (/etc/apt/sources.list) formats.
 */
object MirrorConfigGenerator {

    const val DEFAULT_SUITE = "noble"
    const val KEYRING_PATH = "/usr/share/keyrings/ubuntu-archive-keyring.gpg"

    fun normalizeMirrorUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return MirrorSource.UBUNTU_OFFICIAL.aptBaseUrl
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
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
        return buildString {
            appendLine("Types: deb")
            appendLine("URIs: $uri")
            appendLine("Suites: $suite $suite-updates $suite-backports")
            appendLine("Components: main restricted universe multiverse")
            appendLine("Signed-By: $KEYRING_PATH")
            appendLine()
            appendLine("Types: deb")
            appendLine("URIs: $uri")
            appendLine("Suites: $suite-security")
            appendLine("Components: main restricted universe multiverse")
            append("Signed-By: $KEYRING_PATH")
        }
    }

    fun generateLegacySourcesList(
        mirrorUrl: String,
        suite: String = DEFAULT_SUITE,
    ): String {
        val uri = normalizeMirrorUrl(mirrorUrl)
        return buildString {
            appendLine("deb $uri $suite main restricted universe multiverse")
            appendLine("deb $uri $suite-updates main restricted universe multiverse")
            appendLine("deb $uri $suite-backports main restricted universe multiverse")
            append("deb $uri $suite-security main restricted universe multiverse")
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
