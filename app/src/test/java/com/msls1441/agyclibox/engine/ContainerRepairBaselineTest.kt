package com.msls1441.agyclibox.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.util.TimeZone

class ContainerRepairBaselineTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `ensureHostSideBaselineFiles installs agycli-open-url shims, group GIDs, and agy settings`() {
        val rootfs = tempFolder.newFolder("rootfs")
        val etcDir = File(rootfs, "etc").apply { mkdirs() }
        File(etcDir, "group").writeText("root:x:0:\naid_3003:x:3003:\n")

        ContainerRepairManager.ensureHostSideBaselineFiles(
            rootfsDir = rootfs,
            mirrorUrl = "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
        )

        val shim = File(rootfs, "usr/local/bin/agycli-open-url")
        assertTrue(shim.exists())
        assertTrue(shim.canExecute())
        val shimText = shim.readText()
        assertFalse(shimText.contains("urls.log"))
        assertTrue(shimText.contains("/tmp/.agycli/req"))
        assertTrue(shimText.contains("exit 1"))

        for (alias in listOf("xdg-open", "x-www-browser", "www-browser", "sensible-browser", "open")) {
            val f = File(rootfs, "usr/local/bin/$alias")
            assertTrue("Missing browser shim alias $alias", f.exists())
        }

        assertTrue(File(rootfs, "tmp/.agycli/req").isDirectory)
        assertTrue(File(rootfs, "etc/profile.d/agyclibox_env.sh").isFile)
        assertTrue(File(rootfs, "etc/timezone").isFile)
        assertTrue(
            File(etcDir, "apt/apt.conf.d/99agyclibox-proot").readText()
                .contains("APT::Sandbox::User \"root\""),
        )
        assertTrue(File(etcDir, "resolv.conf").readText().startsWith("nameserver 8.8.8.8"))

        val groupLines = File(etcDir, "group").readLines()
        assertTrue(groupLines.contains("aid_1077:x:1077:"))
        assertTrue(groupLines.contains("aid_9997:x:9997:"))
        assertEquals(1, groupLines.count { it == "aid_3003:x:3003:" })

        val agySettingsFile = File(rootfs, "root/.gemini/antigravity-cli/settings.json")
        assertTrue(agySettingsFile.exists())
        val parsed = Json.parseToJsonElement(agySettingsFile.readText()) as JsonObject
        assertEquals(false, parsed["enableTerminalSandbox"]?.jsonPrimitive?.boolean)
        assertEquals("request-review", parsed["toolPermission"]?.jsonPrimitive?.content)
    }

    @Test
    fun `ensureAgyProotSettings preserves user keys while disabling incompatible sandbox settings`() {
        val rootfs = tempFolder.newFolder("rootfs-preserve")
        val settingsFile = File(rootfs, "root/.gemini/antigravity-cli/settings.json").apply {
            parentFile!!.mkdirs()
            writeText(
                """
                {
                  "model": "gemini-4",
                  "trustedWorkspaces": ["/root/agycli"],
                  "enableTerminalSandbox": true,
                  "toolPermission": "always-proceed",
                  "agentMode": "auto"
                }
                """.trimIndent(),
            )
        }

        ContainerRepairManager.ensureAgyProotSettings(rootfs)
        val parsed = Json.parseToJsonElement(settingsFile.readText()) as JsonObject
        assertEquals("gemini-4", parsed["model"]?.jsonPrimitive?.content)
        assertEquals("/root/agycli", parsed["trustedWorkspaces"]?.jsonArray?.first()?.jsonPrimitive?.content)
        assertEquals(false, parsed["enableTerminalSandbox"]?.jsonPrimitive?.boolean)
        assertEquals("always-proceed", parsed["toolPermission"]?.jsonPrimitive?.content)
        assertEquals("", parsed["agentMode"]?.jsonPrimitive?.content)

        // Also test proceed-in-sandbox -> request-review rewrite
        settingsFile.writeText(
            """
            {
              "enableTerminalSandbox": false,
              "toolPermission": "proceed-in-sandbox"
            }
            """.trimIndent(),
        )
        ContainerRepairManager.ensureAgyProotSettings(rootfs)
        val parsed2 = Json.parseToJsonElement(settingsFile.readText()) as JsonObject
        assertEquals("request-review", parsed2["toolPermission"]?.jsonPrimitive?.content)

        // Malformed JSON must not be overwritten
        val malformed = "{ not valid json"
        settingsFile.writeText(malformed)
        ContainerRepairManager.ensureAgyProotSettings(rootfs)
        assertEquals(malformed, settingsFile.readText())
    }

    @Test
    fun `collectHostGroupIds parses Gid and Groups from status file`() {
        val status = tempFolder.newFile("proc_status")
        status.writeText(
            """
            Name:	agyclibox
            Gid:	10234	10234	10234	10234
            Groups:	3003 9997 20234 50234 
            """.trimIndent(),
        )
        val gids = ContainerRepairManager.collectHostGroupIds(status)
        assertTrue(gids.contains(10234))
        assertTrue(gids.contains(3003))
        assertTrue(gids.contains(9997))
        assertTrue(gids.contains(20234))
        assertTrue(gids.contains(50234))
        assertTrue(gids.contains(1077))
    }

    @Test
    fun `ensureHostSideBaselineFiles replaces dangling resolv conf symlink cleanly`() {
        val rootfs = tempFolder.newFolder("rootfs-dangling")
        val etcDir = File(rootfs, "etc").apply { mkdirs() }
        val resolv = File(etcDir, "resolv.conf")
        Files.createSymbolicLink(resolv.toPath(), Paths.get("../run/systemd/resolve/stub-resolv.conf"))

        ContainerRepairManager.ensureHostSideBaselineFiles(
            rootfsDir = rootfs,
            mirrorUrl = "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
        )
        assertTrue(resolv.exists())
        assertTrue(!Files.isSymbolicLink(resolv.toPath()))
        assertTrue(resolv.readText().startsWith("nameserver 8.8.8.8"))
    }

    @Test
    fun `ensureIdempotentShellEnv deduplicates legacy bashrc and profile entries`() {
        val rootfs = tempFolder.newFolder("rootfs-shell")
        val rootDir = File(rootfs, "root").apply { mkdirs() }
        val legacySnippet = """
            # User customization
            alias ll='ls -la'

            # Added by AgyCLI Box
            export PATH="${'$'}HOME/.local/bin:${'$'}HOME/.claude/local:${'$'}HOME/.npm-global/bin:/usr/local/bin:${'$'}PATH"
            export BROWSER="/usr/local/bin/agycli-open-url"
            [ -f /etc/profile.d/agyclibox_proxy.sh ] && . /etc/profile.d/agyclibox_proxy.sh
        """.trimIndent() + "\n"
        val bashrc = File(rootDir, ".bashrc").apply { writeText(legacySnippet) }
        val profile = File(rootDir, ".profile").apply { writeText(legacySnippet) }

        // Run twice to guarantee strict idempotency
        ContainerRepairManager.ensureIdempotentShellEnv(rootfs)
        ContainerRepairManager.ensureIdempotentShellEnv(rootfs)

        val envProfile = File(rootfs, "etc/profile.d/agyclibox_env.sh").readText()
        assertTrue(envProfile.contains("_agyclibox_prepend_path"))
        assertTrue(envProfile.contains("_AGYCLIBOX_ENV_LOADED=1"))

        val profileText = profile.readText()
        assertTrue(profileText.contains("alias ll='ls -la'"))
        assertFalse(profileText.contains("agyclibox_proxy.sh"))
        assertFalse(profileText.contains("agycli-open-url"))

        val bashrcText = bashrc.readText()
        assertTrue(bashrcText.contains("alias ll='ls -la'"))
        assertEquals(
            1,
            bashrcText.lineSequence().count { it.contains("# >>> AgyCLI Box managed env >>>") },
        )
        assertEquals(
            1,
            bashrcText.lineSequence().count { it.contains("agyclibox_proxy.sh") },
        )
    }

    @Test
    fun `syncHostTimezone writes etc timezone and links etc localtime when zoneinfo exists`() {
        val rootfs = tempFolder.newFolder("rootfs-tz")
        val zoneFile = File(rootfs, "usr/share/zoneinfo/Asia/Shanghai").apply {
            parentFile!!.mkdirs()
            writeText("TZif2-dummy")
        }
        assertTrue(zoneFile.exists())

        ContainerRepairManager.syncHostTimezone(rootfs, TimeZone.getTimeZone("Asia/Shanghai"))

        assertEquals("Asia/Shanghai", File(rootfs, "etc/timezone").readText().trim())
        val localtimePath = File(rootfs, "etc/localtime").toPath()
        assertTrue(Files.isSymbolicLink(localtimePath))
        assertEquals("/usr/share/zoneinfo/Asia/Shanghai", Files.readSymbolicLink(localtimePath).toString())
    }

    @Test
    fun `ensureHostSideBaselineFiles removes legacy urls log file`() {
        val rootfs = tempFolder.newFolder("rootfs-purge-urls")
        val legacyLog = File(rootfs, "tmp/.agycli/urls.log").apply {
            parentFile!!.mkdirs()
            writeText("https://accounts.google.com/o/oauth2/v2/auth?state=secret\n")
        }
        assertTrue(legacyLog.exists())

        ContainerRepairManager.ensureHostSideBaselineFiles(
            rootfsDir = rootfs,
            mirrorUrl = "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
        )
        assertFalse(legacyLog.exists())
        assertTrue(File(rootfs, "tmp/.agycli/req").isDirectory)
    }
}
