package com.msls1441.agyclibox.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AgyWebUiConfigManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun webUiConfig_roundTripPreservesUnknownFieldsAndSidecars() {
        val cfgFile = File(tempFolder.root, "config.json")
        cfgFile.writeText(
            """
            {
              "plugins": {
                "swarm": {
                  "enabled": true,
                  "customNote": "keep-me"
                }
              },
              "userSettings": {
                "remoteControlHostname": "localhost-glowing-meteor",
                "unknownSetting": 42
              },
              "sidecars": {
                "demo": {
                  "argumentValues": { "port": "8080" }
                }
              }
            }
            """.trimIndent(),
        )

        val loaded = AgyWebUiConfigManager.loadWebUiConfig(cfgFile)
        assertTrue(loaded.fileExists)
        assertEquals("localhost-glowing-meteor", loaded.draft.remoteControlHostname)
        assertEquals(true, loaded.draft.pluginEnabledStates["swarm"])
        assertFalse(loaded.draft.enableAdc)

        val updatedDraft = loaded.draft.copy(
            remoteControlHostname = "phone-box",
            cliRemoteControlHostname = "phone-cli",
            enableAdc = true,
            pluginEnabledStates = mapOf("swarm" to false, "extra-plugin" to true),
            permissionsAllow = listOf("command(git status)"),
            permissionsDeny = listOf("command(rm -rf /)"),
        )
        val saved = AgyWebUiConfigManager.saveWebUiDraft(cfgFile, loaded.baseJson, updatedDraft).getOrThrow()

        assertEquals("phone-box", saved.draft.remoteControlHostname)
        assertEquals("phone-cli", saved.draft.cliRemoteControlHostname)
        assertTrue(saved.draft.enableAdc)
        assertEquals(false, saved.draft.pluginEnabledStates["swarm"])
        assertEquals(true, saved.draft.pluginEnabledStates["extra-plugin"])
        assertEquals(listOf("command(git status)"), saved.draft.permissionsAllow)
        assertEquals(listOf("command(rm -rf /)"), saved.draft.permissionsDeny)

        // Ensure unknown keys are preserved losslessly
        val raw = cfgFile.readText()
        assertTrue(raw.contains("\"customNote\": \"keep-me\""))
        assertTrue(raw.contains("\"unknownSetting\": 42"))
        assertTrue(raw.contains("\"sidecars\""))
    }

    @Test
    fun mcpConfig_loadsEmptyAndSavesFormattedJson() {
        val mcpFile = File(tempFolder.root, "mcp_config.json")
        val initial = AgyWebUiConfigManager.loadMcpConfig(mcpFile)
        assertFalse(initial.fileExists)
        assertTrue(initial.rawText.contains("mcpServers"))

        val saved = AgyWebUiConfigManager.saveMcpRawJson(mcpFile, AgyWebUiConfigManager.MCP_SAMPLE_TEMPLATE)
            .getOrThrow()
        assertTrue(saved.fileExists)
        assertTrue(mcpFile.readText().contains("@modelcontextprotocol/server-filesystem"))
    }
}
