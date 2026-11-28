package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MirrorSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorConfigGeneratorTest {

    @Test
    fun `generateDeb822UbuntuSources formats noble suites and mirror uri`() {
        val content = MirrorConfigGenerator.generateDeb822UbuntuSources(
            mirrorUrl = "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports",
        )
        assertTrue(content.contains("Types: deb"))
        assertTrue(content.contains("URIs: https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/"))
        assertTrue(content.contains("Suites: noble noble-updates noble-backports"))
        assertTrue(content.contains("Suites: noble-security"))
        assertTrue(content.contains("Components: main restricted universe multiverse"))
        assertTrue(content.contains("Signed-By: /usr/share/keyrings/ubuntu-archive-keyring.gpg"))
    }

    @Test
    fun `generateLegacySourcesList formats all four noble pockets`() {
        val content = MirrorConfigGenerator.generateLegacySourcesList(
            mirrorUrl = MirrorSource.USTC.aptBaseUrl,
        )
        val lines = content.lines().filter { it.isNotBlank() }
        assertEquals(4, lines.size)
        assertEquals(
            "deb https://mirrors.ustc.edu.cn/ubuntu-ports/ noble main restricted universe multiverse",
            lines[0],
        )
        assertEquals(
            "deb https://mirrors.ustc.edu.cn/ubuntu-ports/ noble-security main restricted universe multiverse",
            lines[3],
        )
    }

    @Test
    fun `resolveMirrorUrl respects custom mirror URL and appends trailing slash`() {
        val container = ContainerConfig(
            id = "c-custom",
            name = "Custom",
            mirrorSource = MirrorSource.CUSTOM,
            customMirrorUrl = "https://mirror.example.com/ubuntu-ports",
        )
        assertEquals(
            "https://mirror.example.com/ubuntu-ports/",
            MirrorConfigGenerator.resolveMirrorUrl(container),
        )
    }

    @Test
    fun `candidateRootfsUrls prioritizes selected mirror then falls back across mirrors`() {
        val container = ContainerConfig(
            id = "c-aliyun",
            name = "Aliyun",
            mirrorSource = MirrorSource.ALIYUN,
        )
        val candidates = MirrorConfigGenerator.candidateRootfsUrls(container)
        assertTrue(candidates.first().contains("mirrors.aliyun.com"))
        assertTrue(candidates.first().endsWith("ubuntu-base-24.04.5-base-arm64.tar.gz"))
        assertTrue(candidates.any { it.contains("mirrors.tuna.tsinghua.edu.cn") })
        assertTrue(candidates.any { it.contains("cdimage.ubuntu.com") })
        for (source in listOf(
            MirrorSource.TUNA,
            MirrorSource.USTC,
            MirrorSource.ALIYUN,
            MirrorSource.HUAWEI,
            MirrorSource.UBUNTU_OFFICIAL,
        )) {
            assertTrue(
                "Missing 24.04.5 primary URL on ${source.name}",
                source.rootfsCandidateUrls.first().endsWith("ubuntu-base-24.04.5-base-arm64.tar.gz"),
            )
            assertTrue(
                "Missing directory index fallback on ${source.name}",
                source.rootfsCandidateUrls.any { it.endsWith("/release/") },
            )
        }
    }

    @Test
    fun `resolveUbuntuBaseArchiveFromHtml selects highest patch version from directory listing`() {
        val html = """
            <html><body>
            <a href="ubuntu-base-24.04-base-arm64.tar.gz">ubuntu-base-24.04-base-arm64.tar.gz</a>
            <a href="ubuntu-base-24.04.3-base-arm64.tar.gz">ubuntu-base-24.04.3-base-arm64.tar.gz</a>
            <a href="ubuntu-base-24.04.5-base-arm64.tar.gz">ubuntu-base-24.04.5-base-arm64.tar.gz</a>
            <a href="ubuntu-base-24.04.4-base-arm64.tar.gz">ubuntu-base-24.04.4-base-arm64.tar.gz</a>
            <a href="ubuntu-base-24.04.5-base-amd64.tar.gz">ubuntu-base-24.04.5-base-amd64.tar.gz</a>
            </body></html>
        """.trimIndent()
        val resolved = MirrorConfigGenerator.resolveUbuntuBaseArchiveFromHtml(
            indexUrl = "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/",
            html = html,
        )
        assertEquals(
            "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz",
            resolved,
        )
    }

    @Test
    fun `resolveUbuntuBaseArchiveFromHtml returns null when no arm64 archive exists`() {
        val html = """<a href="ubuntu-base-24.04.5-base-amd64.tar.gz">amd64</a>"""
        assertNull(
            MirrorConfigGenerator.resolveUbuntuBaseArchiveFromHtml(
                indexUrl = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/",
                html = html,
            ),
        )
    }
}
