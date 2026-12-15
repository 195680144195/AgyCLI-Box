package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.InstallProfile

/**
 * Resolves provisioning, multi-agent installation, repair, and mirror sync script assets
 * along with their guest execution environment variables.
 */
object ProvisioningScriptSelector {

    const val PROVISION_SCRIPT_ASSET = "scripts/provision_container.sh"
    const val INSTALL_AGENTS_SCRIPT_ASSET = "scripts/install_agents.sh"
    const val REPAIR_SCRIPT_ASSET = "scripts/repair_container.sh"
    const val SYNC_MIRROR_SCRIPT_ASSET = "scripts/sync_mirror.sh"
    const val GUEST_SCRIPT_DIR = "/tmp/agycli-scripts"

    data class ScriptSelection(
        val assetPath: String,
        val guestScriptPath: String,
        val extraEnv: Map<String, String> = emptyMap(),
    )

    fun selectProvisioningScript(
        profile: InstallProfile,
        selectedAgents: Collection<String> = emptyList(),
        offlineAgyGuestPath: String? = null,
    ): ScriptSelection {
        val env = LinkedHashMap<String, String>()
        env["AGYCLI_INSTALL_PROFILE"] = profile.profileKey
        val normalizedAgents = AgentRegistry.normalizeIds(selectedAgents)
        if (normalizedAgents.isNotEmpty()) {
            env["AGYCLI_AGENTS"] = normalizedAgents.joinToString(",")
        }
        if (!offlineAgyGuestPath.isNullOrBlank()) {
            env["AGY_OFFLINE_BIN"] = offlineAgyGuestPath
        }
        return ScriptSelection(
            assetPath = PROVISION_SCRIPT_ASSET,
            guestScriptPath = "$GUEST_SCRIPT_DIR/provision_container.sh",
            extraEnv = env,
        )
    }

    fun selectInstallAgentsScript(
        agents: Collection<String>,
        offlineAgyGuestPath: String? = null,
    ): ScriptSelection {
        val env = LinkedHashMap<String, String>()
        val normalizedAgents = AgentRegistry.normalizeIds(agents)
        env["AGYCLI_AGENTS"] = normalizedAgents.joinToString(",")
        if (!offlineAgyGuestPath.isNullOrBlank()) {
            env["AGY_OFFLINE_BIN"] = offlineAgyGuestPath
        }
        return ScriptSelection(
            assetPath = INSTALL_AGENTS_SCRIPT_ASSET,
            guestScriptPath = "$GUEST_SCRIPT_DIR/install_agents.sh",
            extraEnv = env,
        )
    }

    fun selectRepairScript(
        profile: InstallProfile = InstallProfile.MINIMAL,
        agents: Collection<String> = emptyList(),
        offlineAgyGuestPath: String? = null,
    ): ScriptSelection {
        val env = LinkedHashMap<String, String>()
        env["AGYCLI_INSTALL_PROFILE"] = profile.profileKey
        val normalizedAgents = AgentRegistry.normalizeIds(agents)
        if (normalizedAgents.isNotEmpty()) {
            env["AGYCLI_AGENTS"] = normalizedAgents.joinToString(",")
        }
        if (!offlineAgyGuestPath.isNullOrBlank()) {
            env["AGY_OFFLINE_BIN"] = offlineAgyGuestPath
        }
        return ScriptSelection(
            assetPath = REPAIR_SCRIPT_ASSET,
            guestScriptPath = "$GUEST_SCRIPT_DIR/repair_container.sh",
            extraEnv = env,
        )
    }

    fun selectMirrorSyncScript(mirrorUrl: String): ScriptSelection {
        val normalized = MirrorConfigGenerator.normalizeMirrorUrl(mirrorUrl)
        return ScriptSelection(
            assetPath = SYNC_MIRROR_SCRIPT_ASSET,
            guestScriptPath = "$GUEST_SCRIPT_DIR/sync_mirror.sh",
            extraEnv = mapOf("AGY_MIRROR_URL" to normalized),
        )
    }
}
