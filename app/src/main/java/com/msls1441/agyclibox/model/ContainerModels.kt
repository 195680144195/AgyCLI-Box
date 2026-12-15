package com.msls1441.agyclibox.model

import kotlinx.serialization.Serializable

@Serializable
enum class ContainerState {
    NOT_INSTALLED,
    INSTALLING,
    STOPPED,
    RUNNING,
    REPAIRING,
    ERROR,
}

@Serializable
data class ContainerStatus(
    val containerId: String,
    val state: ContainerState = ContainerState.NOT_INSTALLED,
    val activeSessionCount: Int = 0,
    val diskUsageBytes: Long = 0L,
    val agyInstalled: Boolean = false,
    val installedAgents: Set<String> = emptySet(),
    val agyVersion: String? = null,
    val ubuntuVersion: String = "24.04 LTS",
    val lastError: String? = null,
    val lastUpdatedEpochMs: Long = 0L,
) {
    fun effectiveInstalledAgents(): Set<String> =
        if (agyInstalled) installedAgents + AgentRegistry.ID_AGY else installedAgents
}

/**
 * Persistent configuration for a single isolated PRoot Ubuntu 24.04 arm64 container.
 */
@Serializable
data class ContainerConfig(
    val id: String,
    val name: String,
    val distroName: String = "Ubuntu 24.04 LTS",
    val arch: String = "arm64",
    val installProfile: InstallProfile = InstallProfile.MINIMAL,
    val selectedAgents: List<String> = AgentRegistry.defaultSelection(),
    val mirrorSource: MirrorSource = MirrorSource.TUNA,
    val customMirrorUrl: String = "",
    val mounts: List<MountBinding> = listOf(MountBinding.defaultMount()),
    val optionalPackages: List<String> = emptyList(),
    val envVars: Map<String, String> = emptyMap(),
    val createdAtEpochMs: Long = 0L,
    val rootfsInstalled: Boolean = false,
    val agyInstalled: Boolean = false,
    val notes: String = "",
    val agyLaunchArgsOverride: String = "",
) {
    fun effectiveAptMirrorUrl(): String = mirrorSource.resolveAptBaseUrl(customMirrorUrl)
}
