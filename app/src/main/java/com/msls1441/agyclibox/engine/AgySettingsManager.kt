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
 * Strongly-typed visual draft for Google Antigravity CLI (`~/.gemini/antigravity-cli/settings.json`).
 * Aligns with official schema v1 while [AgySettingsManager] preserves all unknown/advanced keys.
 */
data class AgyCliSettingsDraft(
    val agentMode: String = "",
    val toolPermission: String = "request-review",
    val allowNonWorkspaceAccess: Boolean = false,
    val artifactReviewPolicy: String = "asks-for-review",
    val enableTerminalSandbox: Boolean = false,
    val model: String = "",
    val modelProvider: String = "",
    val useG1Credits: Boolean = false,
    val verbosity: String = "medium",
    val colorScheme: String = "terminal",
    val altScreenMode: String = "default",
    val queuedMessages: String = "queue",
    val runningLightSpeed: String = "medium",
    val editor: String = "auto",
    val editorMode: String = "default",
    val notifications: Boolean = false,
    val showTips: Boolean = true,
    val showFeedbackSurvey: Boolean = true,
    val copyOnSelect: Boolean = true,
    val useTerminalCursor: Boolean = false,
    val usageIndicators: List<String> = emptyList(),
    val permissionsAllow: List<String> = emptyList(),
    val permissionsAsk: List<String> = emptyList(),
    val permissionsDeny: List<String> = emptyList(),
    val trustedWorkspaces: List<String> = emptyList(),
)

enum class AgyPermissionPreset(
    val title: String,
    val summary: String,
) {
    STANDARD(
        title = "标准审批",
        summary = "改文件、跑命令和计划均弹窗确认",
    ),
    AUTO_EXEC_KEEP_PLAN(
        title = "自动执行 + 保留计划审批",
        summary = "文件与命令全自动，仅计划审核需确认",
    ),
    FULL_OPEN(
        title = "完全免审",
        summary = "文件、命令、工作区外与计划全部放行",
    ),
}

data class LoadedAgySettings(
    val settingsFile: File,
    val draft: AgyCliSettingsDraft,
    val baseJson: JsonObject,
    val rawText: String,
    val fileExists: Boolean,
    val parseError: String? = null,
    val lastModifiedMs: Long = 0L,
)

/**
 * Lossless AST-level reader & atomic writer for a container's Antigravity CLI `settings.json`.
 * Preserves unknown/future/advanced JSON keys (e.g. `$schema`, `customModelsConfig`, `gcp`,
 * `statusLine`, `sandboxProxy`) whenever visual settings are saved.
 */
object AgySettingsManager {

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    data class OptionItem(
        val value: String,
        val shortLabel: String,
        val description: String,
    )

    val AGENT_MODE_OPTIONS: List<OptionItem> = listOf(
        OptionItem("", "default", "修改文件前弹窗询问"),
        OptionItem("accept-edits", "accept-edits", "自动批准工作区文件修改"),
        OptionItem("plan", "plan", "先规划方案再执行"),
        OptionItem("auto", "auto", "依赖内核沙箱，Android PRoot 不可用"),
    )

    val TOOL_PERMISSION_OPTIONS: List<OptionItem> = listOf(
        OptionItem("request-review", "request-review", "默认：执行命令/网络/MCP 前询问"),
        OptionItem("always-proceed", "always-proceed", "免审执行命令/网络/MCP"),
        OptionItem("strict", "strict", "严格：含读文件在内的所有工具均询问"),
        OptionItem("proceed-in-sandbox", "proceed-in-sandbox", "仅沙箱内免审，PRoot 下等同询问"),
    )

    val ARTIFACT_REVIEW_OPTIONS: List<OptionItem> = listOf(
        OptionItem("asks-for-review", "asks-for-review", "等待你确认计划后再继续"),
        OptionItem("agent-decides", "agent-decides", "由 Agent 决定，当前等同等待确认"),
        OptionItem("always-proceed", "always-proceed", "跳过计划审核自动继续"),
    )

    val MODEL_PROVIDER_OPTIONS: List<OptionItem> = listOf(
        OptionItem("", "Google 账号", "默认使用已登录的 Google 账号"),
        OptionItem("gemini", "Gemini API", "使用 GEMINI_API_KEY 直连 Gemini API"),
    )

    val VERBOSITY_OPTIONS: List<OptionItem> = listOf(
        OptionItem("high", "high", "完整展示工具调用与思考过程"),
        OptionItem("medium", "medium", "默认：适度折叠工具与思考"),
        OptionItem("low", "low", "精简：仅展示主要回复"),
    )

    val COLOR_SCHEME_OPTIONS: List<OptionItem> = listOf(
        OptionItem("terminal", "terminal", "跟随终端自身配色"),
        OptionItem("dark", "dark", "深色主题"),
        OptionItem("light", "light", "浅色主题"),
        OptionItem("tokyo night", "tokyo night", "Tokyo Night 配色"),
        OptionItem("solarized dark", "solarized dark", "Solarized 深色"),
        OptionItem("solarized light", "solarized light", "Solarized 浅色"),
        OptionItem("colorblind-friendly dark", "cb-dark", "色盲友好深色"),
        OptionItem("colorblind-friendly light", "cb-light", "色盲友好浅色"),
        OptionItem("adaptive", "adaptive", "按终端明暗自动切换"),
    )

    val ALT_SCREEN_OPTIONS: List<OptionItem> = listOf(
        OptionItem("default", "default", "推荐：内联滚动，便于手机回看"),
        OptionItem("always", "always", "全屏备用缓冲区"),
        OptionItem("never", "never", "始终禁用备用缓冲区"),
    )

    val QUEUED_MESSAGES_OPTIONS: List<OptionItem> = listOf(
        OptionItem("queue", "queue", "当前轮结束后排队发送"),
        OptionItem("send-immediately", "send-immediately", "立即中断当前轮并发送"),
    )

    val ANIMATION_SPEED_OPTIONS: List<OptionItem> = listOf(
        OptionItem("fast", "fast", "较快动画"),
        OptionItem("medium", "medium", "默认中等速度"),
        OptionItem("slow", "slow", "较慢动画"),
        OptionItem("off", "off", "关闭进度动画"),
    )

    val EDITOR_MODE_OPTIONS: List<OptionItem> = listOf(
        OptionItem("default", "default", "常规文本输入编辑"),
        OptionItem("vim", "vim", "Vim 模态键位编辑"),
    )

    val USAGE_INDICATOR_OPTIONS: List<OptionItem> = listOf(
        OptionItem("context", "上下文占用", "context · 显示当前上下文窗口占用比例"),
        OptionItem("quota", "额度余量", "quota · 显示剩余调用额度"),
        OptionItem("reset", "重置倒计时", "reset · 显示下次额度重置倒计时"),
    )

    val PERMISSION_RULE_TEMPLATES: List<String> = listOf(
        "command(git)",
        "command(python3)",
        "command(npm)",
        "command(rm -rf)",
        "read_file(*)",
        "write_file(*)",
        "read_url(*)",
        "mcp(*)",
    )

    fun settingsFileForContainer(filesDir: File, containerId: String): File =
        ContainerPaths.guestAgySettingsFile(filesDir, containerId)

    fun load(filesDir: File, containerId: String): LoadedAgySettings =
        load(settingsFileForContainer(filesDir, containerId))

    fun load(settingsFile: File): LoadedAgySettings {
        if (!settingsFile.exists()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedAgySettings(
                settingsFile = settingsFile,
                draft = AgyCliSettingsDraft(),
                baseJson = emptyObj,
                rawText = "{}\n",
                fileExists = false,
                parseError = null,
                lastModifiedMs = 0L,
            )
        }
        val lastMod = settingsFile.lastModified()
        val raw = runCatching { settingsFile.readText(Charsets.UTF_8) }.getOrElse { err ->
            val emptyObj = JsonObject(emptyMap())
            return LoadedAgySettings(
                settingsFile = settingsFile,
                draft = AgyCliSettingsDraft(),
                baseJson = emptyObj,
                rawText = "",
                fileExists = true,
                parseError = "读取 settings.json 失败: ${err.message}",
                lastModifiedMs = lastMod,
            )
        }
        if (raw.isBlank()) {
            val emptyObj = JsonObject(emptyMap())
            return LoadedAgySettings(
                settingsFile = settingsFile,
                draft = AgyCliSettingsDraft(),
                baseJson = emptyObj,
                rawText = "{}\n",
                fileExists = true,
                parseError = null,
                lastModifiedMs = lastMod,
            )
        }
        val parsed = runCatching { prettyJson.parseToJsonElement(raw) }
        val jsonObj = parsed.getOrNull() as? JsonObject
        if (parsed.isFailure || jsonObj == null) {
            val errMsg = parsed.exceptionOrNull()?.message ?: "根节点必须是 JSON 对象 ({ ... })"
            return LoadedAgySettings(
                settingsFile = settingsFile,
                draft = AgyCliSettingsDraft(),
                baseJson = JsonObject(emptyMap()),
                rawText = raw,
                fileExists = true,
                parseError = "JSON 格式有误：$errMsg",
                lastModifiedMs = lastMod,
            )
        }
        return LoadedAgySettings(
            settingsFile = settingsFile,
            draft = parseDraftFromJson(jsonObj),
            baseJson = jsonObj,
            rawText = formatJsonObject(jsonObj),
            fileExists = true,
            parseError = null,
            lastModifiedMs = lastMod,
        )
    }

    fun parseDraftFromJson(obj: JsonObject): AgyCliSettingsDraft {
        val permsObj = obj["permissions"] as? JsonObject
        return AgyCliSettingsDraft(
            agentMode = obj.stringOrNull("agentMode") ?: "",
            toolPermission = obj.stringOrNull("toolPermission") ?: "request-review",
            allowNonWorkspaceAccess = obj.booleanOrNull("allowNonWorkspaceAccess") ?: false,
            artifactReviewPolicy = obj.stringOrNull("artifactReviewPolicy") ?: "asks-for-review",
            enableTerminalSandbox = obj.booleanOrNull("enableTerminalSandbox") ?: false,
            model = obj.stringOrNull("model") ?: "",
            modelProvider = obj.stringOrNull("modelProvider") ?: "",
            useG1Credits = obj.booleanOrNull("useG1Credits") ?: false,
            verbosity = obj.stringOrNull("verbosity") ?: "medium",
            colorScheme = obj.stringOrNull("colorScheme") ?: "terminal",
            altScreenMode = obj.stringOrNull("altScreenMode") ?: "default",
            queuedMessages = obj.stringOrNull("queuedMessages") ?: "queue",
            runningLightSpeed = obj.stringOrNull("runningLightSpeed") ?: "medium",
            editor = obj.stringOrNull("editor") ?: "auto",
            editorMode = obj.stringOrNull("editorMode") ?: "default",
            notifications = obj.booleanOrNull("notifications") ?: false,
            showTips = obj.booleanOrNull("showTips") ?: true,
            showFeedbackSurvey = obj.booleanOrNull("showFeedbackSurvey") ?: true,
            copyOnSelect = obj.booleanOrNull("copyOnSelect") ?: true,
            useTerminalCursor = obj.booleanOrNull("useTerminalCursor") ?: false,
            usageIndicators = obj.stringList("usageIndicators"),
            permissionsAllow = permsObj?.stringList("allow").orEmpty(),
            permissionsAsk = permsObj?.stringList("ask").orEmpty(),
            permissionsDeny = permsObj?.stringList("deny").orEmpty(),
            trustedWorkspaces = obj.stringList("trustedWorkspaces"),
        )
    }

    fun applyPreset(draft: AgyCliSettingsDraft, preset: AgyPermissionPreset): AgyCliSettingsDraft {
        return when (preset) {
            AgyPermissionPreset.STANDARD -> draft.copy(
                agentMode = "",
                toolPermission = "request-review",
                allowNonWorkspaceAccess = false,
                artifactReviewPolicy = "asks-for-review",
                enableTerminalSandbox = false,
            )
            AgyPermissionPreset.AUTO_EXEC_KEEP_PLAN -> draft.copy(
                agentMode = "accept-edits",
                toolPermission = "always-proceed",
                allowNonWorkspaceAccess = true,
                artifactReviewPolicy = "asks-for-review",
                enableTerminalSandbox = false,
            )
            AgyPermissionPreset.FULL_OPEN -> draft.copy(
                agentMode = "accept-edits",
                toolPermission = "always-proceed",
                allowNonWorkspaceAccess = true,
                artifactReviewPolicy = "always-proceed",
                enableTerminalSandbox = false,
            )
        }
    }

    /**
     * Merges [draft] into [baseJson] while preserving all unknown/unmanaged keys untouched.
     */
    fun applyDraftToJson(baseJson: JsonObject, draft: AgyCliSettingsDraft): JsonObject {
        val map = LinkedHashMap<String, JsonElement>(baseJson)

        // Core permission & execution settings (always written explicitly so behavior is unambiguous).
        map["agentMode"] = JsonPrimitive(draft.agentMode)
        map["toolPermission"] = JsonPrimitive(draft.toolPermission)
        map["allowNonWorkspaceAccess"] = JsonPrimitive(draft.allowNonWorkspaceAccess)
        map["artifactReviewPolicy"] = JsonPrimitive(draft.artifactReviewPolicy)
        map["enableTerminalSandbox"] = JsonPrimitive(draft.enableTerminalSandbox)

        // Optional string keys (sparse when empty/default unless already present).
        setSparseString(map, "model", draft.model.trim(), defaultValue = "")
        setSparseString(map, "modelProvider", draft.modelProvider.trim(), defaultValue = "")
        setSparseBoolean(map, "useG1Credits", draft.useG1Credits, defaultValue = false)

        setSparseString(map, "verbosity", draft.verbosity, defaultValue = "medium")
        setSparseString(map, "colorScheme", draft.colorScheme, defaultValue = "terminal")
        setSparseString(map, "altScreenMode", draft.altScreenMode, defaultValue = "default")
        setSparseString(map, "queuedMessages", draft.queuedMessages, defaultValue = "queue")
        setSparseString(map, "runningLightSpeed", draft.runningLightSpeed, defaultValue = "medium")
        setSparseString(map, "editor", draft.editor.trim().ifEmpty { "auto" }, defaultValue = "auto")
        setSparseString(map, "editorMode", draft.editorMode, defaultValue = "default")

        setSparseBoolean(map, "notifications", draft.notifications, defaultValue = false)
        setSparseBoolean(map, "showTips", draft.showTips, defaultValue = true)
        setSparseBoolean(map, "showFeedbackSurvey", draft.showFeedbackSurvey, defaultValue = true)
        setSparseBoolean(map, "copyOnSelect", draft.copyOnSelect, defaultValue = true)
        setSparseBoolean(map, "useTerminalCursor", draft.useTerminalCursor, defaultValue = false)

        setSparseStringList(map, "usageIndicators", draft.usageIndicators)
        setSparseStringList(map, "trustedWorkspaces", draft.trustedWorkspaces)

        // Merge permissions object preserving any unknown keys inside `permissions`.
        val existingPerms = (baseJson["permissions"] as? JsonObject)?.toMutableMap() ?: LinkedHashMap()
        setSparseStringList(existingPerms, "allow", draft.permissionsAllow)
        setSparseStringList(existingPerms, "ask", draft.permissionsAsk)
        setSparseStringList(existingPerms, "deny", draft.permissionsDeny)
        if (existingPerms.isEmpty()) {
            map.remove("permissions")
        } else {
            map["permissions"] = JsonObject(existingPerms)
        }

        return JsonObject(map)
    }

    fun formatJsonObject(obj: JsonObject): String =
        prettyJson.encodeToString(JsonObject.serializer(), obj) + "\n"

    fun validateAndFormatRawJson(rawText: String): Result<Pair<JsonObject, String>> = runCatching {
        val trimmed = rawText.trim().ifEmpty { "{}" }
        val element = prettyJson.parseToJsonElement(trimmed)
        val obj = element as? JsonObject
            ?: throw IllegalArgumentException("settings.json 根节点必须是 JSON 对象 ({ ... })")
        obj to formatJsonObject(obj)
    }

    fun saveDraft(
        settingsFile: File,
        baseJson: JsonObject,
        draft: AgyCliSettingsDraft,
    ): Result<LoadedAgySettings> = runCatching {
        val merged = applyDraftToJson(baseJson, draft)
        val formatted = formatJsonObject(merged)
        ContainerRepairManager.writeTextAtomic(settingsFile, formatted)
        LoadedAgySettings(
            settingsFile = settingsFile,
            draft = parseDraftFromJson(merged),
            baseJson = merged,
            rawText = formatted,
            fileExists = true,
            parseError = null,
            lastModifiedMs = settingsFile.lastModified(),
        )
    }

    fun saveRawJson(
        settingsFile: File,
        rawText: String,
    ): Result<LoadedAgySettings> = runCatching {
        val (obj, formatted) = validateAndFormatRawJson(rawText).getOrThrow()
        ContainerRepairManager.writeTextAtomic(settingsFile, formatted)
        LoadedAgySettings(
            settingsFile = settingsFile,
            draft = parseDraftFromJson(obj),
            baseJson = obj,
            rawText = formatted,
            fileExists = true,
            parseError = null,
            lastModifiedMs = settingsFile.lastModified(),
        )
    }

    private fun setSparseString(
        map: MutableMap<String, JsonElement>,
        key: String,
        value: String,
        defaultValue: String,
    ) {
        if (value == defaultValue) {
            map.remove(key)
        } else {
            map[key] = JsonPrimitive(value)
        }
    }

    private fun setSparseBoolean(
        map: MutableMap<String, JsonElement>,
        key: String,
        value: Boolean,
        defaultValue: Boolean,
    ) {
        if (value == defaultValue) {
            map.remove(key)
        } else {
            map[key] = JsonPrimitive(value)
        }
    }

    private fun setSparseStringList(
        map: MutableMap<String, JsonElement>,
        key: String,
        values: List<String>,
    ) {
        val cleaned = values.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            map.remove(key)
        } else {
            map[key] = JsonArray(cleaned.map { JsonPrimitive(it) })
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.stringList(key: String): List<String> =
        (this[key] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
}
