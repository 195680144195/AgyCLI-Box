package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MirrorSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MirrorConfigGeneratorTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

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
    fun `normalizeMirrorUrl and sanitizeSuite reject newline injection and unsafe schemes`() {
        val injected = "https://mirror.example.com/ubuntu-ports/\nTrusted: yes"
        assertEquals(
            MirrorSource.UBUNTU_OFFICIAL.aptBaseUrl,
            MirrorConfigGenerator.normalizeMirrorUrl(injected),
        )
        assertEquals(
            MirrorSource.UBUNTU_OFFICIAL.aptBaseUrl,
            MirrorConfigGenerator.normalizeMirrorUrl("file:///etc/passwd"),
        )
        assertEquals(
            MirrorConfigGenerator.DEFAULT_SUITE,
            MirrorConfigGenerator.sanitizeSuite("noble\nTrusted: yes"),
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

    @Test
    fun `stripDuplicateUbuntuSourcesFromLegacyList removes ubuntu noble duplicates and keeps third-party repos`() {
        val legacyWithOnlyUbuntu = """
            deb https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/ noble main restricted universe multiverse
            deb https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/ noble-updates main restricted universe multiverse
            deb http://ports.ubuntu.com/ubuntu-ports/ noble-security main restricted universe multiverse
        """.trimIndent()

        val cleanedEmpty = MirrorConfigGenerator.stripDuplicateUbuntuSourcesFromLegacyList(
            existingContent = legacyWithOnlyUbuntu,
            mirrorUrl = MirrorSource.TUNA.aptBaseUrl,
        )
        assertEquals(MirrorConfigGenerator.LEGACY_SOURCES_PLACEHOLDER, cleanedEmpty)
        assertFalse(cleanedEmpty.contains("deb "))

        val mixedWithThirdParty = """
            deb https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/ noble main restricted universe multiverse
            deb [signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu noble stable
            deb https://deb.nodesource.com/node_22.x nodistro main
        """.trimIndent()

        val cleanedMixed = MirrorConfigGenerator.stripDuplicateUbuntuSourcesFromLegacyList(
            existingContent = mixedWithThirdParty,
            mirrorUrl = MirrorSource.TUNA.aptBaseUrl,
        )
        assertFalse(cleanedMixed.contains("mirrors.tuna.tsinghua.edu.cn"))
        assertTrue(cleanedMixed.contains("https://download.docker.com/linux/ubuntu noble stable"))
        assertTrue(cleanedMixed.contains("https://deb.nodesource.com/node_22.x nodistro main"))
    }

    @Test
    fun `MirrorSyncManager writeAptSourcesFiles writes deb822 only and deduplicates sources list`() {
        val rootfs = tempFolder.newFolder("rootfs-apt")
        val legacy = File(rootfs, "etc/apt/sources.list").apply {
            parentFile!!.mkdirs()
            writeText(
                MirrorConfigGenerator.generateLegacySourcesList(MirrorSource.TUNA.aptBaseUrl) +
                    "\ndeb [signed-by=/etc/apt/keyrings/custom.gpg] https://pkg.example.com/apt noble main\n",
            )
        }

        MirrorSyncManager.writeAptSourcesFiles(rootfs, MirrorSource.USTC.aptBaseUrl)

        val deb822 = File(rootfs, "etc/apt/sources.list.d/ubuntu.sources").readText()
        assertTrue(deb822.contains("URIs: https://mirrors.ustc.edu.cn/ubuntu-ports/"))
        assertTrue(deb822.contains("Signed-By: /usr/share/keyrings/ubuntu-archive-keyring.gpg"))

        val updatedLegacy = legacy.readText()
        assertFalse(updatedLegacy.contains("mirrors.tuna.tsinghua.edu.cn"))
        assertFalse(updatedLegacy.contains("mirrors.ustc.edu.cn"))
        assertTrue(updatedLegacy.contains("https://pkg.example.com/apt noble main"))
    }
}
