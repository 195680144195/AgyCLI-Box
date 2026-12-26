package com.msls1441.agyclibox.engine

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.File

/**
 * Strongly-typed visual draft for Antigravity WebUI & shared global config
 * (`~/.gemini/config/config.json`). Unknown keys (such as `sidecars` or future fields)
 * are preserved losslessly by [AgyWebUiConfigManager].
 */
data class AgyWebUiConfigDraft(
    val remoteControlHostname: String = "",
    val cliRemoteControlHostname: String = "",
    val enableAdc: Boolean = false,
    val pluginEnabledStates: Map<String, Boolean> = emptyMap(),
    val permissionsAllow: List<String> = emptyList(),
    val permissionsAsk: List<String> = emptyList(),
    val permissionsDeny: List<String> = emptyList(),
)

data class LoadedAgyWebUiConfig(
    val configFile: File,
    val draft: AgyWebUiConfigDraft,
    val baseJson: JsonObject,
    val rawText: String,
    val fileExists: Boolean,
    val parseError: String? = null,
    val lastModifiedMs: Long = 0L,
)

data class LoadedAgyMcpConfig(
    val configFile: File,
    val baseJson: JsonObject,
    val rawText: String,
    val fileExists: Boolean,
    val parseError: String? = null,
    val lastModifiedMs: Long = 0L,
)

/**
 * Lossless AST-level reader & atomic writer for Antigravity WebUI / shared global config
 * (`~/.gemini/config/config.json`) and shared MCP config (`~/.gemini/config/mcp_config.json`).
 */
object AgyWebUiConfigManager {

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    const val MCP_SAMPLE_TEMPLATE: String = """{
  "mcpServers": {
    "filesystem": {
      "command": "npx",
      "args": ["-y", "@modelcontextprotocol/server-filesystem", "/root"]
    }
  }
}
"""

    fun webUiConfigFileForContainer(filesDir: File, containerId: String): File =
        ContainerPaths.guestAgyWebUiConfigFile(filesDir, containerId)

    fun mcpConfigFileForContainer(filesDir: File, containerId: String): File =
        ContainerPaths.guestAgyMcpConfigFile(filesDir, containerId)

    fun loadWebUiConfig(filesDir: File, containerId: String): LoadedAgyWebUiConfig =
        loadWebUiConfig(webUiConfigFileForContainer(filesDir, containerId))

    fun loadWebUiConfig(configFile: File): LoadedAgyWebUiConfig {
        if (!configFile.exists()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedAgyWebUiConfig(
                configFile = configFile,
                draft = AgyWebUiConfigDraft(),
                baseJson = emptyObj,
                rawText = "{}\n",
                fileExists = false,
            )
        }
        val lastMod = configFile.lastModified()
        val raw = runCatching { configFile.readText(Charsets.UTF_8) }.getOrElse { err ->
            return LoadedAgyWebUiConfig(
                configFile = configFile,
                draft = AgyWebUiConfigDraft(),
                baseJson = JsonObject(emptyMap()),
                rawText = "",
                fileExists = true,
                parseError = "读取失败：${err.message}",
                lastModifiedMs = lastMod,
            )
        }
        if (raw.isBlank()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedAgyWebUiConfig(
                configFile = configFile,
                draft = AgyWebUiConfigDraft(),
                baseJson = emptyObj,
                rawText = "{}\n",
                fileExists = true,
                lastModifiedMs = lastMod,
            )
        }
        val parsed = runCatching { prettyJson.parseToJsonElement(raw) }
        val rootObj = parsed.getOrNull() as? JsonObject
        if (rootObj == null) {
            return LoadedAgyWebUiConfig(
                configFile = configFile,
                draft = AgyWebUiConfigDraft(),
                baseJson = JsonObject(emptyMap()),
                rawText = raw,
                fileExists = true,
                parseError = parsed.exceptionOrNull()?.message ?: "JSON 根节点必须是对象 { ... }",
                lastModifiedMs = lastMod,
            )
        }
        return LoadedAgyWebUiConfig(
            configFile = configFile,
            draft = parseDraftFromJson(rootObj),
            baseJson = rootObj,
            rawText = formatJsonObject(rootObj),
            fileExists = true,
            parseError = null,
            lastModifiedMs = lastMod,
        )
    }

    fun parseDraftFromJson(root: JsonObject): AgyWebUiConfigDraft {
        val userSettings = root["userSettings"] as? JsonObject
        val permissions = root["permissions"] as? JsonObject
        val pluginsObj = root["plugins"] as? JsonObject
        val pluginsMap = LinkedHashMap<String, Boolean>()
        pluginsObj?.forEach { (pluginId, value) ->
            val pluginCfg = value as? JsonObject ?: return@forEach
            val enabled = pluginCfg.booleanValue("enabled") ?: return@forEach
            pluginsMap[pluginId] = enabled
        }
        return AgyWebUiConfigDraft(
            remoteControlHostname = userSettings?.stringValue("remoteControlHostname").orEmpty(),
            cliRemoteControlHostname = userSettings?.stringValue("cliRemoteControlHostname").orEmpty(),
            enableAdc = userSettings?.booleanValue("enableAdc") ?: false,
            pluginEnabledStates = pluginsMap,
            permissionsAllow = permissions?.stringList("allow").orEmpty(),
            permissionsAsk = permissions?.stringList("ask").orEmpty(),
            permissionsDeny = permissions?.stringList("deny").orEmpty(),
        )
    }

    fun applyDraftToJson(base: JsonObject, draft: AgyWebUiConfigDraft): JsonObject {
        val out = LinkedHashMap<String, JsonElement>(base)

        // userSettings (preserving unknown keys inside userSettings)
        val existingUserSettings = (base["userSettings"] as? JsonObject)?.let { LinkedHashMap(it) }
            ?: LinkedHashMap()
        val rcHost = draft.remoteControlHostname.trim()
        if (rcHost.isEmpty()) {
            existingUserSettings.remove("remoteControlHostname")
        } else {
            existingUserSettings["remoteControlHostname"] = JsonPrimitive(rcHost)
        }
        val cliRcHost = draft.cliRemoteControlHostname.trim()
        if (cliRcHost.isEmpty()) {
            existingUserSettings.remove("cliRemoteControlHostname")
        } else {
            existingUserSettings["cliRemoteControlHostname"] = JsonPrimitive(cliRcHost)
        }
        if (draft.enableAdc) {
            existingUserSettings["enableAdc"] = JsonPrimitive(true)
        } else if (existingUserSettings.containsKey("enableAdc")) {
            existingUserSettings["enableAdc"] = JsonPrimitive(false)
        }
        if (existingUserSettings.isEmpty()) {
            out.remove("userSettings")
        } else {
            out["userSettings"] = JsonObject(existingUserSettings)
        }

        // plugins (preserving unknown plugins and unknown fields inside each plugin entry)
        if (draft.pluginEnabledStates.isNotEmpty() || base.containsKey("plugins")) {
            val existingPlugins = (base["plugins"] as? JsonObject)?.let { LinkedHashMap(it) }
                ?: LinkedHashMap()
            draft.pluginEnabledStates.forEach { (pluginId, enabled) ->
                val cleanId = pluginId.trim()
                if (cleanId.isEmpty()) return@forEach
                val pluginMap = (existingPlugins[cleanId] as? JsonObject)?.let { LinkedHashMap(it) }
                    ?: LinkedHashMap()
                pluginMap["enabled"] = JsonPrimitive(enabled)
                existingPlugins[cleanId] = JsonObject(pluginMap)
            }
            if (existingPlugins.isEmpty()) {
                out.remove("plugins")
            } else {
                out["plugins"] = JsonObject(existingPlugins)
            }
        }

        // permissions (preserving unknown keys inside permissions)
        val existingPerms = (base["permissions"] as? JsonObject)?.let { LinkedHashMap(it) }
            ?: LinkedHashMap()
        updateStringListKey(existingPerms, "allow", draft.permissionsAllow)
        updateStringListKey(existingPerms, "ask", draft.permissionsAsk)
        updateStringListKey(existingPerms, "deny", draft.permissionsDeny)
        if (existingPerms.isEmpty()) {
            out.remove("permissions")
        } else {
            out["permissions"] = JsonObject(existingPerms)
        }

        return JsonObject(out)
    }

    fun saveWebUiDraft(
        configFile: File,
        baseJson: JsonObject,
        draft: AgyWebUiConfigDraft,
    ): Result<LoadedAgyWebUiConfig> = runCatching {
        val merged = applyDraftToJson(baseJson, draft)
        val formatted = formatJsonObject(merged)
        ContainerRepairManager.writeTextAtomic(configFile, formatted)
        LoadedAgyWebUiConfig(
            configFile = configFile,
            draft = parseDraftFromJson(merged),
            baseJson = merged,
            rawText = formatted,
            fileExists = true,
            parseError = null,
            lastModifiedMs = configFile.lastModified(),
        )
    }

    fun saveWebUiRawJson(configFile: File, raw: String): Result<LoadedAgyWebUiConfig> =
        validateAndFormatRawJson(raw).mapCatching { (obj, formatted) ->
            ContainerRepairManager.writeTextAtomic(configFile, formatted)
            LoadedAgyWebUiConfig(
                configFile = configFile,
                draft = parseDraftFromJson(obj),
                baseJson = obj,
                rawText = formatted,
                fileExists = true,
                parseError = null,
                lastModifiedMs = configFile.lastModified(),
            )
        }

    fun loadMcpConfig(filesDir: File, containerId: String): LoadedAgyMcpConfig =
        loadMcpConfig(mcpConfigFileForContainer(filesDir, containerId))

    fun loadMcpConfig(configFile: File): LoadedAgyMcpConfig {
        if (!configFile.exists()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedAgyMcpConfig(
                configFile = configFile,
                baseJson = emptyObj,
                rawText = "{\n  \"mcpServers\": {}\n}\n",
                fileExists = false,
            )
        }
        val lastMod = configFile.lastModified()
        val raw = runCatching { configFile.readText(Charsets.UTF_8) }.getOrElse { err ->
            return LoadedAgyMcpConfig(
                configFile = configFile,
                baseJson = JsonObject(emptyMap()),
                rawText = "",
                fileExists = true,
                parseError = "读取失败：${err.message}",
                lastModifiedMs = lastMod,
            )
        }
        if (raw.isBlank()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedAgyMcpConfig(
                configFile = configFile,
                baseJson = emptyObj,
                rawText = "{\n  \"mcpServers\": {}\n}\n",
                fileExists = true,
                lastModifiedMs = lastMod,
            )
        }
        val parsed = runCatching { prettyJson.parseToJsonElement(raw) }
        val rootObj = parsed.getOrNull() as? JsonObject
        if (rootObj == null) {
            return LoadedAgyMcpConfig(
                configFile = configFile,
                baseJson = JsonObject(emptyMap()),
                rawText = raw,
                fileExists = true,
                parseError = parsed.exceptionOrNull()?.message ?: "JSON 根节点必须是对象 { ... }",
                lastModifiedMs = lastMod,
            )
        }
        return LoadedAgyMcpConfig(
            configFile = configFile,
            baseJson = rootObj,
            rawText = formatJsonObject(rootObj),
            fileExists = true,
            parseError = null,
            lastModifiedMs = lastMod,
        )
    }

    fun saveMcpRawJson(configFile: File, raw: String): Result<LoadedAgyMcpConfig> =
        validateAndFormatRawJson(raw).mapCatching { (obj, formatted) ->
            ContainerRepairManager.writeTextAtomic(configFile, formatted)
            LoadedAgyMcpConfig(
                configFile = configFile,
                baseJson = obj,
                rawText = formatted,
                fileExists = true,
                parseError = null,
                lastModifiedMs = configFile.lastModified(),
            )
        }

    fun formatJsonObject(obj: JsonObject): String =
        prettyJson.encodeToString(JsonObject.serializer(), obj) + "\n"

    fun validateAndFormatRawJson(raw: String): Result<Pair<JsonObject, String>> = runCatching {
        val trimmed = raw.trim()
        val effective = trimmed.ifEmpty { "{}" }
        val element = prettyJson.parseToJsonElement(effective)
        val obj = element as? JsonObject
            ?: throw IllegalArgumentException("配置文件根节点必须是 JSON 对象 { ... }")
        obj to formatJsonObject(obj)
    }

    private fun updateStringListKey(
        target: MutableMap<String, JsonElement>,
        key: String,
        values: List<String>,
    ) {
        val cleaned = values.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            target.remove(key)
        } else {
            target[key] = JsonArray(cleaned.map { JsonPrimitive(it) })
        }
    }

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.booleanValue(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.stringList(key: String): List<String> =
        (this[key] as? JsonArray)?.mapNotNull { el ->
            (el as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        }.orEmpty()
}
