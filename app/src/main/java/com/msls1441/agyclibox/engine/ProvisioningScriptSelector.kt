package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.InstallProfile

/**
 * Resolves provisioning and maintenance script assets + guest execution environment
 * for Minimal, Full, Repair, and MirrorSync workflows.
 */
object ProvisioningScriptSelector {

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
        optionalPackages: List<String> = emptyList(),
        offlineAgyGuestPath: String? = null,
    ): ScriptSelection {
        val asset = profile.scriptAssetName
        val fileName = asset.substringAfterLast('/')
        val env = LinkedHashMap<String, String>()
        val cleanedExtras = optionalPackages.map { it.trim() }.filter { it.isNotEmpty() }
        if (profile == InstallProfile.FULL && cleanedExtras.isNotEmpty()) {
            env["AGY_EXTRA_PACKAGES"] = cleanedExtras.joinToString(" ")
        }
        if (!offlineAgyGuestPath.isNullOrBlank()) {
            env["AGY_OFFLINE_BIN"] = offlineAgyGuestPath
        }
        return ScriptSelection(
            assetPath = asset,
            guestScriptPath = "$GUEST_SCRIPT_DIR/$fileName",
            extraEnv = env,
        )
    }

    fun selectRepairScript(offlineAgyGuestPath: String? = null): ScriptSelection {
        val env = if (!offlineAgyGuestPath.isNullOrBlank()) {
            mapOf("AGY_OFFLINE_BIN" to offlineAgyGuestPath)
        } else {
            emptyMap()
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
