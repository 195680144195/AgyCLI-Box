package com.msls1441.agyclibox.engine

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.File

// =================================================================================================
// OpenAI Codex CLI (`~/.codex/config.toml`)
// =================================================================================================

data class CodexConfigDraft(
    val model: String = "",
    val modelProvider: String = "",
    val approvalPolicy: String = "",
    val sandboxMode: String = "",
    val modelReasoningEffort: String = "",
    val webSearch: String = "",
    val disableDaemonAutoStart: Boolean = false,
)

enum class CodexPermissionPreset(
    val title: String,
    val summary: String,
) {
    PROOT_RECOMMENDED(
        title = "PRoot 推荐（免沙箱 + 保留确认）",
        summary = "关闭内核 bwrap 沙箱限制，执行危险操作前仍提示确认",
    ),
    PROOT_FULL_OPEN(
        title = "PRoot 完全免审",
        summary = "免沙箱且自动执行所有操作，适合隔离容器内无人值守",
    ),
    STANDARD(
        title = "标准工作区沙箱",
        summary = "workspace-write + on-request（Android PRoot 下 bwrap 不可用）",
    ),
}

data class LoadedCodexConfig(
    val configFile: File,
    val draft: CodexConfigDraft,
    val rawText: String,
    val fileExists: Boolean,
    val lastModifiedMs: Long = 0L,
)

/**
 * Lossless line-preserving reader and atomic writer for OpenAI Codex CLI (`~/.codex/config.toml`).
 * Preserves comments, `[profiles.*]`, `[mcp_servers.*]`, `[model_providers.*]`, and unknown keys.
 */
object CodexConfigManager {

    val APPROVAL_POLICY_OPTIONS: List<AgySettingsManager.OptionItem> = listOf(
        AgySettingsManager.OptionItem("", "默认（不显式指定）", "交由 Codex 默认策略决定"),
        AgySettingsManager.OptionItem("on-request", "on-request", "推荐：模型按需请求审批"),
        AgySettingsManager.OptionItem("untrusted", "untrusted", "除只读命令外每次均审批"),
        AgySettingsManager.OptionItem("on-failure", "on-failure", "仅命令失败或升级权限时审批"),
        AgySettingsManager.OptionItem("never", "never", "永不询问，自动执行所有操作"),
    )

    val SANDBOX_MODE_OPTIONS: List<AgySettingsManager.OptionItem> = listOf(
        AgySettingsManager.OptionItem("", "默认（不显式指定）", "交由 Codex 默认沙箱策略"),
        AgySettingsManager.OptionItem("danger-full-access", "danger-full-access", "PRoot 推荐：免内核沙箱直接读写执行"),
        AgySettingsManager.OptionItem("workspace-write", "workspace-write", "仅工作区可写（需内核 bwrap）"),
        AgySettingsManager.OptionItem("read-only", "read-only", "只读分析模式"),
    )

    val REASONING_EFFORT_OPTIONS: List<AgySettingsManager.OptionItem> = listOf(
        AgySettingsManager.OptionItem("", "默认", "跟随所选模型默认推理深度"),
        AgySettingsManager.OptionItem("low", "low", "较快响应，轻量推理"),
        AgySettingsManager.OptionItem("medium", "medium", "平衡速度与质量"),
        AgySettingsManager.OptionItem("high", "high", "深度推理，适合复杂编码与排错"),
        AgySettingsManager.OptionItem("xhigh", "xhigh", "最高推理深度（支持模型可用）"),
    )

    val WEB_SEARCH_OPTIONS: List<AgySettingsManager.OptionItem> = listOf(
        AgySettingsManager.OptionItem("", "默认", "跟随 Codex 默认联网搜索设置"),
        AgySettingsManager.OptionItem("cached", "cached", "使用缓存搜索结果"),
        AgySettingsManager.OptionItem("live", "live", "实时联网搜索"),
        AgySettingsManager.OptionItem("disabled", "disabled", "禁用联网搜索"),
    )

    val MODEL_SUGGESTIONS: List<String> = listOf(
        "gpt-5.3-codex",
        "gpt-5.2-codex",
        "gpt-5-codex",
        "o3",
    )

    fun configFileForContainer(filesDir: File, containerId: String): File =
        ContainerPaths.guestCodexConfigFile(filesDir, containerId)

    fun load(filesDir: File, containerId: String): LoadedCodexConfig =
        load(configFileForContainer(filesDir, containerId))

    fun load(configFile: File): LoadedCodexConfig {
        if (!configFile.exists()) {
            return LoadedCodexConfig(
                configFile = configFile,
                draft = CodexConfigDraft(),
                rawText = "",
                fileExists = false,
                lastModifiedMs = 0L,
            )
        }
        val raw = runCatching { configFile.readText(Charsets.UTF_8) }.getOrDefault("")
        return LoadedCodexConfig(
            configFile = configFile,
            draft = parseDraftFromToml(raw),
            rawText = raw,
            fileExists = true,
            lastModifiedMs = configFile.lastModified(),
        )
    }

    fun applyPreset(current: CodexConfigDraft, preset: CodexPermissionPreset): CodexConfigDraft =
        when (preset) {
            CodexPermissionPreset.PROOT_RECOMMENDED -> current.copy(
                sandboxMode = "danger-full-access",
                approvalPolicy = "on-request",
            )
            CodexPermissionPreset.PROOT_FULL_OPEN -> current.copy(
                sandboxMode = "danger-full-access",
                approvalPolicy = "never",
            )
            CodexPermissionPreset.STANDARD -> current.copy(
                sandboxMode = "workspace-write",
                approvalPolicy = "on-request",
            )
        }

    fun parseDraftFromToml(raw: String): CodexConfigDraft {
        var currentSection = ""
        val topLevel = LinkedHashMap<String, String>()
        var disableDaemon = false

        val kvRegex = Regex("""^\s*([A-Za-z0-9_.-]+)\s*=\s*(.+?)\s*$""")
        val sectionRegex = Regex("""^\s*\[([^\[\]]+)]\s*(?:#.*)?$""")

        var multilineDelimiter: String? = null
        for (rawLine in raw.lineSequence()) {
            if (multilineDelimiter != null) {
                if (rawLine.contains(multilineDelimiter)) {
                    multilineDelimiter = null
                }
                continue
            }
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue

            val secMatch = sectionRegex.matchEntire(trimmed)
            if (secMatch != null) {
                currentSection = secMatch.groupValues[1].trim()
                continue
            }

            val eqIdx = rawLine.indexOf('=')
            val rhs = if (eqIdx >= 0) rawLine.substring(eqIdx + 1) else ""
            val opensDoubleMl = rhs.contains("\"\"\"") && rhs.indexOf("\"\"\"") == rhs.lastIndexOf("\"\"\"")
            val opensSingleMl = !opensDoubleMl && rhs.contains("'''") && rhs.indexOf("'''") == rhs.lastIndexOf("'''")
            if (opensDoubleMl) {
                multilineDelimiter = "\"\"\""
                continue
            }
            if (opensSingleMl) {
                multilineDelimiter = "'''"
                continue
            }

            val kvMatch = kvRegex.matchEntire(trimmed) ?: continue
            val key = kvMatch.groupValues[1].trim()
            val valueRaw = stripInlineComment(kvMatch.groupValues[2]).trim()

            if (currentSection.isEmpty()) {
                topLevel[key] = unquoteTomlString(valueRaw)
            } else if (currentSection == "features" && key == "daemon_auto_start") {
                if (valueRaw.equals("false", ignoreCase = true)) {
                    disableDaemon = true
                }
            }
        }

        return CodexConfigDraft(
            model = topLevel["model"].orEmpty(),
            modelProvider = topLevel["model_provider"].orEmpty(),
            approvalPolicy = topLevel["approval_policy"].orEmpty(),
            sandboxMode = topLevel["sandbox_mode"].orEmpty(),
            modelReasoningEffort = topLevel["model_reasoning_effort"].orEmpty(),
            webSearch = topLevel["web_search"].orEmpty(),
            disableDaemonAutoStart = disableDaemon,
        )
    }

    fun applyDraftToToml(baseToml: String, draft: CodexConfigDraft): String {
        val desiredTopLevel = linkedMapOf(
            "model" to draft.model.trim(),
            "model_provider" to draft.modelProvider.trim(),
            "approval_policy" to draft.approvalPolicy.trim(),
            "sandbox_mode" to draft.sandboxMode.trim(),
            "model_reasoning_effort" to draft.modelReasoningEffort.trim(),
            "web_search" to draft.webSearch.trim(),
        )

        val lines = if (baseToml.isEmpty()) {
            mutableListOf()
        } else {
            baseToml.replace("\r\n", "\n").trimEnd('\n').split('\n').toMutableList()
        }

        val kvRegex = Regex("""^\s*([A-Za-z0-9_.-]+)\s*=.*$""")
        val sectionRegex = Regex("""^\s*\[([^\[\]]+)]\s*(?:#.*)?$""")

        val out = mutableListOf<String>()
        val writtenTopKeys = HashSet<String>()
        var currentSection = ""
        var insertedMissingTopKeys = false
        var sawFeaturesSection = false
        var wroteDaemonKey = false

        fun flushMissingTopKeys() {
            if (insertedMissingTopKeys) return
            insertedMissingTopKeys = true
            for ((k, v) in desiredTopLevel) {
                if (k !in writtenTopKeys && v.isNotEmpty()) {
                    out += "$k = ${quoteTomlString(v)}"
                    writtenTopKeys += k
                }
            }
        }

        var multilineDelimiter: String? = null
        var dropMultilineLines = false
        for (line in lines) {
            if (multilineDelimiter != null) {
                if (!dropMultilineLines) {
                    out += line
                }
                if (line.contains(multilineDelimiter)) {
                    multilineDelimiter = null
                    dropMultilineLines = false
                }
                continue
            }

            val trimmed = line.trim()
            val secMatch = sectionRegex.matchEntire(trimmed)
            if (secMatch != null) {
                if (currentSection.isEmpty()) {
                    flushMissingTopKeys()
                    if (out.isNotEmpty() && out.last().isNotBlank()) {
                        out += ""
                    }
                } else if (currentSection == "features" && draft.disableDaemonAutoStart && !wroteDaemonKey) {
                    out += "daemon_auto_start = false"
                    wroteDaemonKey = true
                }
                currentSection = secMatch.groupValues[1].trim()
                if (currentSection == "features") {
                    sawFeaturesSection = true
                }
                out += line
                continue
            }

            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                out += line
                continue
            }

            val eqIdx = line.indexOf('=')
            val rhs = if (eqIdx >= 0) line.substring(eqIdx + 1) else ""
            val opensDoubleMl = rhs.contains("\"\"\"") && rhs.indexOf("\"\"\"") == rhs.lastIndexOf("\"\"\"")
            val opensSingleMl = !opensDoubleMl && rhs.contains("'''") && rhs.indexOf("'''") == rhs.lastIndexOf("'''")

            val kvMatch = kvRegex.matchEntire(trimmed)
            if (kvMatch != null && currentSection.isEmpty()) {
                val key = kvMatch.groupValues[1].trim()
                if (key in desiredTopLevel) {
                    val value = desiredTopLevel[key].orEmpty()
                    writtenTopKeys += key
                    if (value.isNotEmpty()) {
                        out += "$key = ${quoteTomlString(value)}"
                    }
                    if (opensDoubleMl) {
                        multilineDelimiter = "\"\"\""
                        dropMultilineLines = true
                    } else if (opensSingleMl) {
                        multilineDelimiter = "'''"
                        dropMultilineLines = true
                    }
                    continue
                }
            } else if (kvMatch != null && currentSection == "features") {
                val key = kvMatch.groupValues[1].trim()
                if (key == "daemon_auto_start") {
                    wroteDaemonKey = true
                    if (draft.disableDaemonAutoStart) {
                        out += "daemon_auto_start = false"
                    }
                    continue
                }
            }

            if (opensDoubleMl) {
                multilineDelimiter = "\"\"\""
                dropMultilineLines = false
            } else if (opensSingleMl) {
                multilineDelimiter = "'''"
                dropMultilineLines = false
            }
            out += line
        }

        if (currentSection.isEmpty()) {
            flushMissingTopKeys()
        } else if (currentSection == "features" && draft.disableDaemonAutoStart && !wroteDaemonKey) {
            out += "daemon_auto_start = false"
            wroteDaemonKey = true
        }

        if (draft.disableDaemonAutoStart && !sawFeaturesSection) {
            if (out.isNotEmpty() && out.last().isNotBlank()) {
                out += ""
            }
            out += "[features]"
            out += "daemon_auto_start = false"
        }

        val joined = out.joinToString("\n").trimEnd('\n')
        return if (joined.isEmpty()) "" else "$joined\n"
    }

    fun saveDraft(configFile: File, baseToml: String, draft: CodexConfigDraft): Result<LoadedCodexConfig> =
        runCatching {
            val formatted = applyDraftToToml(baseToml, draft)
            ContainerRepairManager.writeTextAtomic(configFile, formatted)
            LoadedCodexConfig(
                configFile = configFile,
                draft = parseDraftFromToml(formatted),
                rawText = formatted,
                fileExists = true,
                lastModifiedMs = configFile.lastModified(),
            )
        }

    fun saveRawToml(configFile: File, rawText: String): Result<LoadedCodexConfig> =
        runCatching {
            val normalized = rawText.replace("\r\n", "\n")
            val finalText = if (normalized.isNotEmpty() && !normalized.endsWith("\n")) "$normalized\n" else normalized
            ContainerRepairManager.writeTextAtomic(configFile, finalText)
            LoadedCodexConfig(
                configFile = configFile,
                draft = parseDraftFromToml(finalText),
                rawText = finalText,
                fileExists = true,
                lastModifiedMs = configFile.lastModified(),
            )
        }

    private fun stripInlineComment(value: String): String {
        var inDouble = false
        var inSingle = false
        var escaped = false
        val sb = StringBuilder()
        for (ch in value) {
            if (escaped) {
                sb.append(ch)
                escaped = false
                continue
            }
            if (ch == '\\' && inDouble) {
                sb.append(ch)
                escaped = true
                continue
            }
            if (ch == '"' && !inSingle) inDouble = !inDouble
            else if (ch == '\'' && !inDouble) inSingle = !inSingle
            else if (ch == '#' && !inDouble && !inSingle) break
            sb.append(ch)
        }
        return sb.toString()
    }

    private fun unquoteTomlString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
            return trimmed.substring(1, trimmed.length - 1)
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
        }
        if (trimmed.length >= 2 && trimmed.startsWith('\'') && trimmed.endsWith('\'')) {
            return trimmed.substring(1, trimmed.length - 1)
        }
        return trimmed
    }

    private fun quoteTomlString(value: String): String {
        val sb = StringBuilder(value.length + 4)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch.code < 0x20 || ch.code == 0x7F) {
                    sb.append(String.format(java.util.Locale.US, "\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }
}

// =================================================================================================
// Anthropic Claude Code (`~/.claude/settings.json`)
// =================================================================================================

data class ClaudeSettingsDraft(
    val model: String = "",
    val defaultMode: String = "",
    val alwaysThinkingEnabled: Boolean = false,
    val apiBaseUrl: String = "",
    val authToken: String = "",
    val permissionsAllow: List<String> = emptyList(),
    val permissionsAsk: List<String> = emptyList(),
    val permissionsDeny: List<String> = emptyList(),
)

enum class ClaudePermissionPreset(
    val title: String,
    val summary: String,
) {
    STANDARD(
        title = "标准审批",
        summary = "default · 未命中规则的操作均弹窗确认",
    ),
    ACCEPT_EDITS(
        title = "自动批准改文件",
        summary = "acceptEdits · 自动应用代码修改，命令仍需确认",
    ),
    BYPASS_ALL(
        title = "完全免审",
        summary = "bypassPermissions · 跳过全部权限确认，适合隔离容器",
    ),
}

data class LoadedClaudeSettings(
    val settingsFile: File,
    val draft: ClaudeSettingsDraft,
    val baseJson: JsonObject,
    val rawText: String,
    val fileExists: Boolean,
    val parseError: String? = null,
    val lastModifiedMs: Long = 0L,
)

/**
 * Lossless AST-level reader and atomic writer for Anthropic Claude Code (`~/.claude/settings.json`).
 * Preserves unknown/advanced keys (e.g. `$schema`, `hooks`, `mcpServers`, `statusLine`, extra `env`).
 */
object ClaudeSettingsManager {

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    val DEFAULT_MODE_OPTIONS: List<AgySettingsManager.OptionItem> = listOf(
        AgySettingsManager.OptionItem("", "默认（不显式指定）", "跟随 Claude Code 默认行为"),
        AgySettingsManager.OptionItem("default", "default", "标准：未配置规则的操作均询问"),
        AgySettingsManager.OptionItem("acceptEdits", "acceptEdits", "自动批准文件读写编辑"),
        AgySettingsManager.OptionItem("plan", "plan", "先规划方案再执行"),
        AgySettingsManager.OptionItem("dontAsk", "dontAsk", "尽量不询问，遵循已配置拒绝规则"),
        AgySettingsManager.OptionItem("bypassPermissions", "bypassPermissions", "跳过全部权限检查（仅隔离容器推荐）"),
    )

    val MODEL_SUGGESTIONS: List<String> = listOf(
        "sonnet",
        "opus",
        "haiku",
    )

    val PERMISSION_RULE_TEMPLATES: List<String> = listOf(
        "Bash(git *)",
        "Bash(npm run *)",
        "Bash(python3 *)",
        "Bash(rm -rf *)",
        "Read(.env*)",
        "Edit(*)",
        "WebFetch(*)",
    )

    fun settingsFileForContainer(filesDir: File, containerId: String): File =
        ContainerPaths.guestClaudeSettingsFile(filesDir, containerId)

    fun load(filesDir: File, containerId: String): LoadedClaudeSettings =
        load(settingsFileForContainer(filesDir, containerId))

    fun load(settingsFile: File): LoadedClaudeSettings {
        if (!settingsFile.exists()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedClaudeSettings(
                settingsFile = settingsFile,
                draft = ClaudeSettingsDraft(),
                baseJson = emptyObj,
                rawText = "{}\n",
                fileExists = false,
                parseError = null,
                lastModifiedMs = 0L,
            )
        }
        val lastMod = settingsFile.lastModified()
        val raw = runCatching { settingsFile.readText(Charsets.UTF_8) }.getOrElse { err ->
            return LoadedClaudeSettings(
                settingsFile = settingsFile,
                draft = ClaudeSettingsDraft(),
                baseJson = JsonObject(emptyMap()),
                rawText = "",
                fileExists = true,
                parseError = "读取失败：${err.message}",
                lastModifiedMs = lastMod,
            )
        }
        if (raw.isBlank()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedClaudeSettings(
                settingsFile = settingsFile,
                draft = ClaudeSettingsDraft(),
                baseJson = emptyObj,
                rawText = "{}\n",
                fileExists = true,
                parseError = null,
                lastModifiedMs = lastMod,
            )
        }
        val parsed = runCatching { prettyJson.parseToJsonElement(raw) }
        val rootObj = parsed.getOrNull() as? JsonObject
        if (rootObj == null) {
            return LoadedClaudeSettings(
                settingsFile = settingsFile,
                draft = ClaudeSettingsDraft(),
                baseJson = JsonObject(emptyMap()),
                rawText = raw,
                fileExists = true,
                parseError = parsed.exceptionOrNull()?.message ?: "JSON 根节点必须是对象 { ... }",
                lastModifiedMs = lastMod,
            )
        }
        return LoadedClaudeSettings(
            settingsFile = settingsFile,
            draft = parseDraftFromJson(rootObj),
            baseJson = rootObj,
            rawText = formatJsonObject(rootObj),
            fileExists = true,
            parseError = null,
            lastModifiedMs = lastMod,
        )
    }

    fun applyPreset(current: ClaudeSettingsDraft, preset: ClaudePermissionPreset): ClaudeSettingsDraft =
        when (preset) {
            ClaudePermissionPreset.STANDARD -> current.copy(defaultMode = "default")
            ClaudePermissionPreset.ACCEPT_EDITS -> current.copy(defaultMode = "acceptEdits")
            ClaudePermissionPreset.BYPASS_ALL -> current.copy(defaultMode = "bypassPermissions")
        }

    fun parseDraftFromJson(root: JsonObject): ClaudeSettingsDraft {
        val perms = root["permissions"] as? JsonObject
        val env = root["env"] as? JsonObject
        return ClaudeSettingsDraft(
            model = root.stringValue("model").orEmpty(),
            defaultMode = perms?.stringValue("defaultMode").orEmpty(),
            alwaysThinkingEnabled = root.booleanValue("alwaysThinkingEnabled") ?: false,
            apiBaseUrl = env?.stringValue("ANTHROPIC_BASE_URL").orEmpty(),
            authToken = env?.stringValue("ANTHROPIC_AUTH_TOKEN").orEmpty(),
            permissionsAllow = perms?.stringList("allow").orEmpty(),
            permissionsAsk = perms?.stringList("ask").orEmpty(),
            permissionsDeny = perms?.stringList("deny").orEmpty(),
        )
    }

    fun applyDraftToJson(base: JsonObject, draft: ClaudeSettingsDraft): JsonObject {
        val out = LinkedHashMap<String, JsonElement>(base)

        val trimmedModel = draft.model.trim()
        if (trimmedModel.isEmpty()) out.remove("model") else out["model"] = JsonPrimitive(trimmedModel)

        if (draft.alwaysThinkingEnabled) {
            out["alwaysThinkingEnabled"] = JsonPrimitive(true)
        } else if (base.containsKey("alwaysThinkingEnabled")) {
            out["alwaysThinkingEnabled"] = JsonPrimitive(false)
        }

        // permissions object (preserving unknown keys)
        val existingPerms = (base["permissions"] as? JsonObject)?.let { LinkedHashMap(it) } ?: LinkedHashMap()
        val mode = draft.defaultMode.trim()
        if (mode.isEmpty()) existingPerms.remove("defaultMode") else existingPerms["defaultMode"] = JsonPrimitive(mode)
        updateStringListKey(existingPerms, "allow", draft.permissionsAllow)
        updateStringListKey(existingPerms, "ask", draft.permissionsAsk)
        updateStringListKey(existingPerms, "deny", draft.permissionsDeny)
        if (existingPerms.isEmpty()) out.remove("permissions") else out["permissions"] = JsonObject(existingPerms)

        // env object (preserving unknown env vars)
        val existingEnv = (base["env"] as? JsonObject)?.let { LinkedHashMap(it) } ?: LinkedHashMap()
        val baseUrl = draft.apiBaseUrl.trim()
        val token = draft.authToken.trim()
        if (baseUrl.isEmpty()) existingEnv.remove("ANTHROPIC_BASE_URL") else existingEnv["ANTHROPIC_BASE_URL"] = JsonPrimitive(baseUrl)
        if (token.isEmpty()) existingEnv.remove("ANTHROPIC_AUTH_TOKEN") else existingEnv["ANTHROPIC_AUTH_TOKEN"] = JsonPrimitive(token)
        if (existingEnv.isEmpty()) out.remove("env") else out["env"] = JsonObject(existingEnv)

        return JsonObject(out)
    }

    fun formatJsonObject(obj: JsonObject): String =
        prettyJson.encodeToString(JsonObject.serializer(), obj) + "\n"

    fun validateAndFormatRawJson(raw: String): Result<Pair<JsonObject, String>> = runCatching {
        val trimmed = raw.trim()
        val effective = trimmed.ifEmpty { "{}" }
        val element = prettyJson.parseToJsonElement(effective)
        val obj = element as? JsonObject
            ?: throw IllegalArgumentException("settings.json 根节点必须是 JSON 对象 { ... }")
        obj to formatJsonObject(obj)
    }

    fun saveDraft(
        settingsFile: File,
        baseJson: JsonObject,
        draft: ClaudeSettingsDraft,
    ): Result<LoadedClaudeSettings> = runCatching {
        val merged = applyDraftToJson(baseJson, draft)
        val formatted = formatJsonObject(merged)
        ContainerRepairManager.writeTextAtomic(settingsFile, formatted)
        LoadedClaudeSettings(
            settingsFile = settingsFile,
            draft = parseDraftFromJson(merged),
            baseJson = merged,
            rawText = formatted,
            fileExists = true,
            parseError = null,
            lastModifiedMs = settingsFile.lastModified(),
        )
    }

    fun saveRawJson(settingsFile: File, raw: String): Result<LoadedClaudeSettings> =
        validateAndFormatRawJson(raw).mapCatching { (obj, formatted) ->
            ContainerRepairManager.writeTextAtomic(settingsFile, formatted)
            LoadedClaudeSettings(
                settingsFile = settingsFile,
                draft = parseDraftFromJson(obj),
                baseJson = obj,
                rawText = formatted,
                fileExists = true,
                parseError = null,
                lastModifiedMs = settingsFile.lastModified(),
            )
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
