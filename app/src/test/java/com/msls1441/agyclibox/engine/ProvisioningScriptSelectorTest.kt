package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.InstallProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProvisioningScriptSelectorTest {

    @Test
    fun `install profile exposes only minimal and standard tiers and migrates legacy values`() {
        assertEquals(listOf(InstallProfile.MINIMAL, InstallProfile.STANDARD), InstallProfile.entries)
        assertEquals("minimal", InstallProfile.MINIMAL.profileKey)
        assertEquals("standard", InstallProfile.STANDARD.profileKey)

        assertEquals(InstallProfile.MINIMAL, Json.decodeFromString<InstallProfile>("\"ULTRA_MINIMAL\""))
        assertEquals(InstallProfile.MINIMAL, Json.decodeFromString<InstallProfile>("\"MINIMAL\""))
        assertEquals(InstallProfile.STANDARD, Json.decodeFromString<InstallProfile>("\"FULL\""))
        assertEquals(InstallProfile.STANDARD, Json.decodeFromString<InstallProfile>("\"STANDARD\""))
        assertEquals(InstallProfile.MINIMAL, Json.decodeFromString<InstallProfile>("\"UNKNOWN\""))
        assertEquals("\"STANDARD\"", Json.encodeToString(InstallProfile.STANDARD))
    }

    @Test
    fun `agent registry normalizes deduplicates and preserves canonical order`() {
        val normalized = AgentRegistry.normalizeIds(listOf(" CLAUDE ", "codex", "unknown", "agy", "CODEX"))
        assertEquals(listOf(AgentRegistry.ID_AGY, AgentRegistry.ID_CODEX, AgentRegistry.ID_CLAUDE), normalized)
        assertTrue(AgentRegistry.normalizeIds(emptyList()).isEmpty())
    }

    @Test
    fun `minimal pure container selects unified provision script without agents`() {
        val selection = ProvisioningScriptSelector.selectProvisioningScript(
            profile = InstallProfile.MINIMAL,
            selectedAgents = emptyList(),
        )
        assertEquals("scripts/provision_container.sh", selection.assetPath)
        assertEquals("/tmp/agycli-scripts/provision_container.sh", selection.guestScriptPath)
        assertEquals("minimal", selection.extraEnv["AGYCLI_INSTALL_PROFILE"])
        assertFalse(selection.extraEnv.containsKey("AGYCLI_AGENTS"))
        assertFalse(selection.extraEnv.containsKey("AGY_OFFLINE_BIN"))
    }

    @Test
    fun `standard container passes normalized agents and offline agy path`() {
        val selection = ProvisioningScriptSelector.selectProvisioningScript(
            profile = InstallProfile.STANDARD,
            selectedAgents = listOf("claude", "agy", "codex"),
            offlineAgyGuestPath = "/tmp/agy-offline/agy",
        )
        assertEquals("scripts/provision_container.sh", selection.assetPath)
        assertEquals("/tmp/agycli-scripts/provision_container.sh", selection.guestScriptPath)
        assertEquals("standard", selection.extraEnv["AGYCLI_INSTALL_PROFILE"])
        assertEquals("agy,codex,claude", selection.extraEnv["AGYCLI_AGENTS"])
        assertEquals("/tmp/agy-offline/agy", selection.extraEnv["AGY_OFFLINE_BIN"])
    }

    @Test
    fun `install agents script resolves expected asset and environment`() {
        val selection = ProvisioningScriptSelector.selectInstallAgentsScript(
            agents = listOf("codex", "claude"),
            offlineAgyGuestPath = null,
        )
        assertEquals("scripts/install_agents.sh", selection.assetPath)
        assertEquals("/tmp/agycli-scripts/install_agents.sh", selection.guestScriptPath)
        assertEquals("codex,claude", selection.extraEnv["AGYCLI_AGENTS"])
        assertFalse(selection.extraEnv.containsKey("AGY_OFFLINE_BIN"))
    }

    @Test
    fun `repair and mirror sync scripts resolve expected asset paths and agents`() {
        val pureRepair = ProvisioningScriptSelector.selectRepairScript(
            profile = InstallProfile.MINIMAL,
            agents = emptyList(),
        )
        assertEquals("scripts/repair_container.sh", pureRepair.assetPath)
        assertEquals("/tmp/agycli-scripts/repair_container.sh", pureRepair.guestScriptPath)
        assertEquals("minimal", pureRepair.extraEnv["AGYCLI_INSTALL_PROFILE"])
        assertFalse(pureRepair.extraEnv.containsKey("AGYCLI_AGENTS"))

        val agentRepair = ProvisioningScriptSelector.selectRepairScript(
            profile = InstallProfile.STANDARD,
            agents = listOf("codex", "agy"),
            offlineAgyGuestPath = "/tmp/agy-offline/agy",
        )
        assertEquals("standard", agentRepair.extraEnv["AGYCLI_INSTALL_PROFILE"])
        assertEquals("agy,codex", agentRepair.extraEnv["AGYCLI_AGENTS"])
        assertEquals("/tmp/agy-offline/agy", agentRepair.extraEnv["AGY_OFFLINE_BIN"])

        val mirror = ProvisioningScriptSelector.selectMirrorSyncScript("https://mirrors.aliyun.com/ubuntu-ports")
        assertEquals("scripts/sync_mirror.sh", mirror.assetPath)
        assertEquals("/tmp/agycli-scripts/sync_mirror.sh", mirror.guestScriptPath)
        assertTrue(mirror.extraEnv["AGY_MIRROR_URL"]!!.endsWith("/"))
    }
}
