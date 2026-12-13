package com.msls1441.agyclibox.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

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
        assertTrue(shimText.contains("/tmp/.agycli/urls.log"))
        assertTrue(shimText.contains("/tmp/.agycli/open_url.req"))

        for (alias in listOf("xdg-open", "x-www-browser", "www-browser", "sensible-browser", "open")) {
            val f = File(rootfs, "usr/local/bin/$alias")
            assertTrue("Missing browser shim alias $alias", f.exists())
        }

        assertTrue(File(rootfs, "tmp/.agycli").isDirectory)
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
}
