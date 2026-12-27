package com.msls1441.agyclibox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.MountBinding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.containerDataStore: DataStore<Preferences> by preferencesDataStore(name = "agyclibox_containers")

/**
 * DataStore-backed repository managing multi-container configurations, active container selection,
 * host-to-guest bind mounts, and runtime container status snapshots.
 */
class ContainerRepository(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = DefaultJson,
) {
    constructor(context: Context) : this(context.applicationContext.containerDataStore)

    private val _statuses = MutableStateFlow<Map<String, ContainerStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, ContainerStatus>> = _statuses.asStateFlow()

    val containers: Flow<List<ContainerConfig>> = dataStore.data.map { prefs ->
        decodeContainers(prefs[KEY_CONTAINERS_JSON])
    }

    val activeContainerId: Flow<String> = dataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_CONTAINER_ID] ?: DEFAULT_CONTAINER_ID
    }

    val activeContainer: Flow<ContainerConfig?> = combine(containers, activeContainerId) { list, activeId ->
        list.firstOrNull { it.id == activeId } ?: list.firstOrNull()
    }

    suspend fun ensureDefaultContainer(): ContainerConfig {
        var result: ContainerConfig? = null
        dataStore.edit { prefs ->
            val current = decodeContainers(prefs[KEY_CONTAINERS_JSON]).toMutableList()
            if (current.isEmpty()) {
                val defaultConfig = defaultContainerConfig()
                current.add(defaultConfig)
                prefs[KEY_CONTAINERS_JSON] = json.encodeToString(current)
                prefs[KEY_ACTIVE_CONTAINER_ID] = defaultConfig.id
                result = defaultConfig
            } else {
                val activeId = prefs[KEY_ACTIVE_CONTAINER_ID]
                val resolved = current.firstOrNull { it.id == activeId } ?: current.first()
                if (activeId != resolved.id) {
                    prefs[KEY_ACTIVE_CONTAINER_ID] = resolved.id
                }
                result = resolved
            }
        }
        return result ?: defaultContainerConfig()
    }

    suspend fun getContainersSnapshot(): List<ContainerConfig> = containers.first()

    suspend fun getActiveContainerSnapshot(): ContainerConfig? = activeContainer.first()

    suspend fun getContainer(id: String): ContainerConfig? =
        getContainersSnapshot().firstOrNull { it.id == id }

    suspend fun createContainer(
        name: String,
        profile: InstallProfile = InstallProfile.MINIMAL,
        selectedAgents: List<String> = AgentRegistry.defaultSelection(),
        mirrorSource: MirrorSource = MirrorSource.TUNA,
        customMirrorUrl: String = "",
        mounts: List<MountBinding> = listOf(MountBinding.defaultMount()),
        optionalPackages: List<String> = emptyList(),
        activate: Boolean = true,
    ): ContainerConfig {
        val sanitizedId = generateContainerId(name)
        val normalizedMounts = if (mounts.isEmpty()) listOf(MountBinding.defaultMount()) else mounts
        val created = ContainerConfig(
            id = sanitizedId,
            name = name.trim().ifEmpty { "Ubuntu 24.04" },
            installProfile = profile,
            selectedAgents = AgentRegistry.normalizeIds(selectedAgents),
            mirrorSource = mirrorSource,
            customMirrorUrl = customMirrorUrl.trim(),
            mounts = normalizedMounts,
            optionalPackages = optionalPackages,
            createdAtEpochMs = System.currentTimeMillis(),
        )
        dataStore.edit { prefs ->
            val current = decodeContainers(prefs[KEY_CONTAINERS_JSON]).toMutableList()
            current.add(created)
            prefs[KEY_CONTAINERS_JSON] = json.encodeToString(current)
            if (activate || prefs[KEY_ACTIVE_CONTAINER_ID].isNullOrBlank()) {
                prefs[KEY_ACTIVE_CONTAINER_ID] = created.id
            }
        }
        updateStatus(
            ContainerStatus(
                containerId = created.id,
                state = ContainerState.NOT_INSTALLED,
                lastUpdatedEpochMs = System.currentTimeMillis(),
            ),
        )
        return created
    }

    suspend fun upsertContainer(config: ContainerConfig) {
        dataStore.edit { prefs ->
            val current = decodeContainers(prefs[KEY_CONTAINERS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == config.id }
            if (idx >= 0) {
                current[idx] = config
            } else {
                current.add(config)
            }
            prefs[KEY_CONTAINERS_JSON] = json.encodeToString(current)
        }
    }

    suspend fun setActiveContainer(id: String) {
        dataStore.edit { prefs ->
            val current = decodeContainers(prefs[KEY_CONTAINERS_JSON])
            if (current.any { it.id == id }) {
                prefs[KEY_ACTIVE_CONTAINER_ID] = id
            }
        }
    }

    suspend fun deleteContainer(id: String) {
        dataStore.edit { prefs ->
            val current = decodeContainers(prefs[KEY_CONTAINERS_JSON]).filterNot { it.id == id }
            prefs[KEY_CONTAINERS_JSON] = json.encodeToString(current)
            if (prefs[KEY_ACTIVE_CONTAINER_ID] == id) {
                prefs[KEY_ACTIVE_CONTAINER_ID] = current.firstOrNull()?.id ?: DEFAULT_CONTAINER_ID
            }
        }
        _statuses.update { it - id }
    }

    suspend fun updateMirror(
        containerId: String,
        mirrorSource: MirrorSource,
        customMirrorUrl: String = "",
    ) {
        mutateContainer(containerId) { c ->
            c.copy(mirrorSource = mirrorSource, customMirrorUrl = customMirrorUrl.trim())
        }
    }

    suspend fun renameContainer(containerId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        mutateContainer(containerId) { c ->
            c.copy(name = trimmed)
        }
    }

    suspend fun updateSelectedAgents(containerId: String, agents: Collection<String>) {
        val normalized = AgentRegistry.normalizeIds(agents)
        mutateContainer(containerId) { c ->
            c.copy(selectedAgents = normalized)
        }
    }

    suspend fun updateAgyLaunchArgsOverride(containerId: String, rawArgs: String) {
        val trimmed = rawArgs.trim()
        mutateContainer(containerId) { c ->
            val nextArgs = c.agentLaunchArgs.toMutableMap()
            if (trimmed.isEmpty()) {
                nextArgs.remove(AgentRegistry.ID_AGY)
            } else {
                nextArgs[AgentRegistry.ID_AGY] = trimmed
            }
            c.copy(
                agyLaunchArgsOverride = trimmed,
                agentLaunchArgs = nextArgs,
            )
        }
    }

    suspend fun updateAgentLaunchConfig(
        containerId: String,
        autoLaunchAgentId: String,
        agentLaunchArgs: Map<String, String>,
    ) {
        val cleanedAuto = autoLaunchAgentId.trim().lowercase().takeIf {
            it.isNotEmpty() && AgentRegistry.findById(it) != null
        }.orEmpty()
        val cleanedArgs = LinkedHashMap<String, String>()
        for ((k, v) in agentLaunchArgs) {
            val key = k.trim().lowercase()
            val value = v.trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                cleanedArgs[key] = value
            }
        }
        val agyArgs = cleanedArgs[AgentRegistry.ID_AGY].orEmpty()
        mutateContainer(containerId) { c ->
            c.copy(
                autoLaunchAgentId = cleanedAuto,
                agentLaunchArgs = cleanedArgs,
                agyLaunchArgsOverride = agyArgs,
            )
        }
    }

    suspend fun updateCachedDetection(
        containerId: String,
        installedAgents: Collection<String>,
        agentsScanned: Boolean = true,
        diskUsageBytes: Long? = null,
        rootfsInstalled: Boolean? = null,
    ) {
        val normalized = AgentRegistry.normalizeIds(installedAgents)
        val agyReady = AgentRegistry.ID_AGY in normalized
        mutateContainer(containerId) { c ->
            c.copy(
                rootfsInstalled = rootfsInstalled ?: c.rootfsInstalled,
                agyInstalled = agyReady,
                agentsScanned = agentsScanned,
                cachedInstalledAgents = normalized,
                cachedDiskUsageBytes = diskUsageBytes ?: c.cachedDiskUsageBytes,
            )
        }
    }

    suspend fun addMount(containerId: String, mount: MountBinding) {
        val withId = if (mount.id.isBlank()) {
            mount.copy(id = "mnt-${UUID.randomUUID().toString().take(8)}")
        } else {
            mount
        }
        mutateContainer(containerId) { c ->
            val updated = c.mounts.filterNot { it.id == withId.id } + withId
            c.copy(mounts = updated)
        }
    }

    suspend fun updateMount(containerId: String, mount: MountBinding) {
        mutateContainer(containerId) { c ->
            val updated = c.mounts.map { existing -> if (existing.id == mount.id) mount else existing }
            c.copy(mounts = updated)
        }
    }

    suspend fun toggleMount(containerId: String, mountId: String, enabled: Boolean) {
        mutateContainer(containerId) { c ->
            c.copy(
                mounts = c.mounts.map { m ->
                    if (m.id == mountId) m.copy(enabled = enabled) else m
                },
            )
        }
    }

    suspend fun removeMount(containerId: String, mountId: String) {
        mutateContainer(containerId) { c ->
            c.copy(mounts = c.mounts.filterNot { it.id == mountId && !it.isDefault })
        }
    }

    suspend fun updateInstallConfig(
        containerId: String,
        installProfile: InstallProfile?,
        selectedAgents: List<String>,
    ) {
        mutateContainer(containerId) { c ->
            c.copy(
                installProfile = installProfile ?: c.installProfile,
                selectedAgents = AgentRegistry.normalizeIds(selectedAgents),
            )
        }
    }

    suspend fun markInstalled(
        containerId: String,
        rootfsInstalled: Boolean,
        agyInstalled: Boolean? = null,
    ) {
        mutateContainer(containerId) { c ->
            c.copy(
                rootfsInstalled = rootfsInstalled,
                agyInstalled = agyInstalled ?: c.agyInstalled,
            )
        }
    }

    fun updateStatus(status: ContainerStatus) {
        _statuses.update { map ->
            map + (status.containerId to status.copy(lastUpdatedEpochMs = System.currentTimeMillis()))
        }
    }

    fun getStatus(containerId: String): ContainerStatus =
        _statuses.value[containerId] ?: ContainerStatus(containerId = containerId)

    private suspend fun mutateContainer(
        containerId: String,
        transform: (ContainerConfig) -> ContainerConfig,
    ) {
        dataStore.edit { prefs ->
            val raw = prefs[KEY_CONTAINERS_JSON]
            val parsed = decodeContainersOrNull(raw)
            if (parsed == null && !raw.isNullOrBlank()) {
                // Preserve corrupt JSON backup before writing to avoid silent total metadata loss.
                prefs[KEY_CONTAINERS_JSON_CORRUPT_BACKUP] = raw
                android.util.Log.e("ContainerRepository", "Corrupt containers_json backed up before edit")
            }
            val current = (parsed ?: emptyList()).map { c ->
                if (c.id == containerId) transform(c) else c
            }
            prefs[KEY_CONTAINERS_JSON] = json.encodeToString(current)
        }
    }

    private fun decodeContainersOrNull(raw: String?): List<ContainerConfig>? {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ContainerConfig>>(raw) }.getOrNull()
    }

    private fun decodeContainers(raw: String?): List<ContainerConfig> =
        decodeContainersOrNull(raw) ?: run {
            android.util.Log.e("ContainerRepository", "Failed to decode containers_json (length=${raw?.length ?: 0})")
            emptyList()
        }

    private fun generateContainerId(name: String): String {
        val slug = name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(18)
            .ifEmpty { "ubuntu" }
        val suffix = UUID.randomUUID().toString().take(6)
        return "$slug-$suffix"
    }

    companion object {
        const val DEFAULT_CONTAINER_ID = "default-ubuntu"
        private val KEY_CONTAINERS_JSON = stringPreferencesKey("containers_json")
        private val KEY_CONTAINERS_JSON_CORRUPT_BACKUP = stringPreferencesKey("containers_json_corrupt_backup")
        private val KEY_ACTIVE_CONTAINER_ID = stringPreferencesKey("active_container_id")

        val DefaultJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun defaultContainerConfig(): ContainerConfig = ContainerConfig(
            id = DEFAULT_CONTAINER_ID,
            name = "Ubuntu 24.04 (默认)",
            installProfile = InstallProfile.MINIMAL,
            mirrorSource = MirrorSource.TUNA,
            mounts = listOf(MountBinding.defaultMount()),
            createdAtEpochMs = System.currentTimeMillis(),
        )
    }
}
