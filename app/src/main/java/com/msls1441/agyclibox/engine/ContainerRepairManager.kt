package com.msls1441.agyclibox.engine

import android.content.Context
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ProxyConfig
import com.msls1441.agyclibox.model.RepairResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

/**
 * Executes one-click container repair (一键修复环境) to fix DNS, /etc/hosts,
 * permissions, dpkg/apt state, ~/.bashrc PATH, and agy symlinks without touching
 * user data or shared host mounts.
 */
class ContainerRepairManager(
    private val context: Context,
    private val containerRepository: ContainerRepository,
    private val settingsRepository: SettingsRepository,
    private val processRunner: ProotProcessRunner = ProotProcessRunner(context),
) {

    suspend fun repairContainer(
        containerId: String,
        onLog: ((String) -> Unit)? = null,
    ): RepairResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val logs = mutableListOf<String>()
        val stepsCompleted = mutableListOf<String>()

        fun emit(line: String) {
            logs += line
            onLog?.invoke(line)
        }

        val container = containerRepository.getContainer(containerId)
        if (container == null) {
            return@withContext RepairResult(
                containerId = containerId,
                success = false,
                summary = "找不到容器 ($containerId)",
                errorMessage = "Container not found",
                durationMs = System.currentTimeMillis() - startMs,
            )
        }

        if (!ContainerPaths.isRootfsPopulated(context.filesDir, containerId)) {
            return@withContext RepairResult(
                containerId = containerId,
                success = false,
                summary = "容器 rootfs 尚未安装，请先下载或导入离线包",
                errorMessage = "Rootfs not installed",
                durationMs = System.currentTimeMillis() - startMs,
            )
        }

        val previousStatus = containerRepository.getStatus(containerId)
        containerRepository.updateStatus(
            previousStatus.copy(
                state = ContainerState.REPAIRING,
                lastError = null,
            ),
        )

        try {
            emit("[Host] Preparing PRoot binaries, tmp dir, and fake /proc/stat...")
            ProotBinaryResolver.preparePathsConfig(context, container)
            if (!ProotBinaryResolver.hasValidBinaries(context)) {
                val msg = "Missing PRoot native binaries (libproot.so)"
                emit("[Host] ERROR: $msg")
                containerRepository.updateStatus(
                    previousStatus.copy(state = ContainerState.ERROR, lastError = msg),
                )
                return@withContext RepairResult(
                    containerId = containerId,
                    success = false,
                    summary = "PRoot 组件缺失，请重新导入离线包或检查架构",
                    logs = logs,
                    errorMessage = msg,
                    durationMs = System.currentTimeMillis() - startMs,
                )
            }
            stepsCompleted += "Host PRoot runtime verified"

            // Ensure baseline DNS & APT mirror files exist before invoking PRoot apt commands
            val rootfs = ContainerPaths.rootfsDir(context.filesDir, containerId)
            ensureHostSideBaselineFiles(rootfs, container.effectiveAptMirrorUrl())
            stepsCompleted += "Baseline resolv.conf, hosts, and APT mirror synced"

            val offlineAgyFile = File(ContainerPaths.guestOfflineStagingDir(context.filesDir, containerId), "agy")
            val offlineGuestPath = if (offlineAgyFile.exists() && offlineAgyFile.length() > 0L) {
                "/tmp/agy-offline/agy"
            } else {
                null
            }

            val existingAgents = ContainerPaths.detectInstalledAgents(context.filesDir, containerId)
            val repairAgents = AgentRegistry.normalizeIds(container.selectedAgents + existingAgents)
            val selection = ProvisioningScriptSelector.selectRepairScript(
                profile = container.installProfile,
                agents = repairAgents,
                offlineAgyGuestPath = offlineGuestPath,
            )
            val settings = settingsRepository.getSnapshot()
            syncProxyProfile(rootfs, settings.proxyConfig)
            emit("[PRoot] Running repair_container.sh (profile=${container.installProfile.profileKey}, agents=${repairAgents.joinToString(",")})...")

            val execResult = processRunner.runScript(
                container = container,
                selection = selection,
                proxyConfig = settings.proxyConfig,
                onLog = { line ->
                    logs += line
                    if (line.contains("Step ") || line.contains("completed")) {
                        stepsCompleted += line
                    }
                    onLog?.invoke(line)
                },
            )

            val detectedAfter = ContainerPaths.detectInstalledAgents(context.filesDir, containerId)
            val agyAvailable = AgentRegistry.ID_AGY in detectedAfter
            val success = execResult.exitCode == 0
            containerRepository.updateCachedDetection(
                containerId = containerId,
                installedAgents = detectedAfter,
                agentsScanned = true,
                rootfsInstalled = true,
            )

            val finalState = if (previousStatus.activeSessionCount > 0) {
                ContainerState.RUNNING
            } else {
                ContainerState.STOPPED
            }
            containerRepository.updateStatus(
                previousStatus.copy(
                    state = if (execResult.exitCode == 0 || execResult.exitCode == 2) finalState else ContainerState.ERROR,
                    agyInstalled = agyAvailable,
                    installedAgents = detectedAfter,
                    lastError = if (execResult.exitCode == 0) null else "Repair exited with code ${execResult.exitCode}",
                ),
            )

            val summary = when {
                execResult.exitCode == 0 && detectedAfter.isNotEmpty() -> {
                    val labels = detectedAfter.mapNotNull { AgentRegistry.findById(it)?.shortName }
                    "容器环境修复完成，已就绪：${labels.joinToString(" / ")}"
                }
                execResult.exitCode == 0 -> "容器基础环境修复完成"
                execResult.exitCode == 2 -> "系统依赖与权限已修复，但部分 Agent 尚未安装成功（请检查网络或代理）"
                else -> "修复过程返回错误码 ${execResult.exitCode}"
            }

            RepairResult(
                containerId = containerId,
                success = success,
                summary = summary,
                stepsCompleted = stepsCompleted,
                logs = logs,
                agyAvailable = agyAvailable,
                errorMessage = if (execResult.exitCode == 0) null else "Exit code ${execResult.exitCode}",
                durationMs = System.currentTimeMillis() - startMs,
            )
        } catch (t: Throwable) {
            val err = t.message ?: t.javaClass.simpleName
            emit("[Repair] Exception: $err")
            containerRepository.updateStatus(
                previousStatus.copy(state = ContainerState.ERROR, lastError = err),
            )
            RepairResult(
                containerId = containerId,
                success = false,
                summary = "环境修复失败: $err",
                stepsCompleted = stepsCompleted,
                logs = logs,
                agyAvailable = ContainerPaths.isAgyInstalled(context.filesDir, containerId),
                errorMessage = err,
                durationMs = System.currentTimeMillis() - startMs,
            )
        }
    }

    companion object {
        private const val DEFAULT_RESOLV_CONF =
            "nameserver 8.8.8.8\nnameserver 1.1.1.1\nnameserver 223.5.5.5\n"

        private val BROWSER_SHIM_NAMES = listOf(
            "xdg-open",
            "x-www-browser",
            "www-browser",
            "sensible-browser",
            "open",
        )

        private val FALLBACK_ANDROID_GIDS = listOf(1077, 3003, 9997)

        private val OPEN_URL_SHIM_SCRIPT = """
            #!/bin/sh
            URL=""
            for arg in "${'$'}@"; do
                case "${'$'}arg" in
                    http://*|https://*)
                        URL="${'$'}arg"
                        break
                        ;;
                esac
            done
            if [ -z "${'$'}URL" ]; then
                URL="${'$'}{1:-}"
            fi
            [ -n "${'$'}URL" ] || exit 0
            mkdir -p /tmp/.agycli
            printf '%s\n' "${'$'}URL" >> /tmp/.agycli/urls.log
            printf '%s\n' "${'$'}URL" > /tmp/.agycli/open_url.req
            exit 0
        """.trimIndent() + "\n"

        fun ensureHostSideBaselineFiles(rootfsDir: File, mirrorUrl: String) {
            val etcDir = File(rootfsDir, "etc").apply { mkdirs() }
            val resolv = File(etcDir, "resolv.conf")
            val resolvPath = resolv.toPath()
            if (Files.isSymbolicLink(resolvPath) && !resolv.exists()) {
                // Remove dangling symlink shipped by Ubuntu LXC rootfs images before writing.
                runCatching { Files.deleteIfExists(resolvPath) }
            }
            val existingResolv = if (resolv.exists()) runCatching { resolv.readText() }.getOrDefault("") else ""
            val firstNameserver = existingResolv.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("nameserver") }
            if (existingResolv.isBlank() ||
                firstNameserver == null ||
                firstNameserver.contains("223.5.5.5")
            ) {
                if (Files.isSymbolicLink(resolvPath)) {
                    runCatching { Files.deleteIfExists(resolvPath) }
                }
                resolv.writeText(DEFAULT_RESOLV_CONF)
            }

            val hosts = File(etcDir, "hosts")
            if (!hosts.exists() || hosts.length() == 0L) {
                hosts.writeText("127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n")
            }

            val aptConfDir = File(etcDir, "apt/apt.conf.d").apply { mkdirs() }
            File(aptConfDir, "99agyclibox-proot").writeText("APT::Sandbox::User \"root\";\n")

            File(rootfsDir, "tmp/.agycli").apply {
                mkdirs()
                setReadable(true, false)
                setWritable(true, false)
                setExecutable(true, false)
            }

            installUrlBrowserShims(rootfsDir)
            ensureMissingGroupEntries(File(etcDir, "group"), collectHostGroupIds())
            ensureAgyProotSettings(rootfsDir)
            ensureCodexProotSettings(rootfsDir)

            MirrorSyncManager.writeAptSourcesFiles(rootfsDir, mirrorUrl)
        }

        private val agySettingsJson = Json { prettyPrint = true }

        fun ensureAgyProotSettings(rootfsDir: File) {
            val settingsFile = File(rootfsDir, "root/.gemini/antigravity-cli/settings.json")
            val raw = if (settingsFile.exists()) {
                runCatching { settingsFile.readText() }.getOrNull()
            } else {
                null
            }

            if (raw.isNullOrBlank()) {
                settingsFile.parentFile?.mkdirs()
                val initial = JsonObject(
                    linkedMapOf(
                        "enableTerminalSandbox" to JsonPrimitive(false),
                        "toolPermission" to JsonPrimitive("request-review"),
                    ),
                )
                writeTextAtomic(
                    settingsFile,
                    agySettingsJson.encodeToString(JsonObject.serializer(), initial) + "\n",
                )
                return
            }

            val parsed = runCatching {
                agySettingsJson.parseToJsonElement(raw) as? JsonObject
            }.getOrNull() ?: return

            val updated = parsed.toMutableMap()
            var changed = false

            val currentSandbox = (updated["enableTerminalSandbox"] as? JsonPrimitive)?.booleanOrNull
            if (currentSandbox != false) {
                updated["enableTerminalSandbox"] = JsonPrimitive(false)
                changed = true
            }

            val currentToolPerm = (updated["toolPermission"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
            if (currentToolPerm == null || currentToolPerm == "proceed-in-sandbox") {
                updated["toolPermission"] = JsonPrimitive("request-review")
                changed = true
            }

            val currentAgentMode = (updated["agentMode"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
            if (currentAgentMode == "auto") {
                updated["agentMode"] = JsonPrimitive("")
                changed = true
            }

            if (changed) {
                writeTextAtomic(
                    settingsFile,
                    agySettingsJson.encodeToString(JsonObject.serializer(), JsonObject(updated)) + "\n",
                )
            }
        }

        /**
         * Ensures OpenAI Codex CLI works reliably inside Android PRoot whenever Codex is present:
         * 1. Disables `features.daemon_auto_start` because PRoot translates
         *    `/root/.codex/app-server-control/app-server-control.sock` to a >108-byte host path
         *    exceeding Linux UNIX_PATH_MAX, causing the background app-server socket bind to fail.
         * 2. Defaults `sandbox_mode` to `"danger-full-access"` only when unset (bwrap user-ns
         *    sandboxing is unavailable under Android PRoot).
         * Preserves all user comments, models, providers, profiles, and MCP server sections.
         */
        fun ensureCodexProotSettings(rootfsDir: File) {
            val codexDir = File(rootfsDir, "root/.codex")
            val codexPresent = codexDir.isDirectory ||
                ContainerPaths.resolveGuestPath(rootfsDir, "root/.local/bin/codex")?.let { it.exists() && it.isFile } == true ||
                ContainerPaths.resolveGuestPath(rootfsDir, "usr/local/bin/codex")?.let { it.exists() && it.isFile } == true
            if (!codexPresent) return

            // Remove stale Unix control socket if left over from an earlier failed daemon attempt
            val staleSock = File(codexDir, "app-server-control/app-server-control.sock")
            if (staleSock.exists()) {
                runCatching { staleSock.delete() }
            }

            val configFile = File(codexDir, "config.toml")
            val loaded = CodexConfigManager.load(configFile)
            val needDisableDaemon = !loaded.draft.disableDaemonAutoStart
            val needDefaultSandbox = loaded.draft.sandboxMode.isBlank()
            if (!needDisableDaemon && !needDefaultSandbox) return

            val updatedDraft = loaded.draft.copy(
                disableDaemonAutoStart = true,
                sandboxMode = loaded.draft.sandboxMode.ifBlank { "danger-full-access" },
            )
            CodexConfigManager.saveDraft(configFile, loaded.rawText, updatedDraft)
        }

        fun writeTextAtomic(targetFile: File, content: String) {
            val parent = targetFile.parentFile?.apply { mkdirs() }
            val tmpFile = File(parent, ".${targetFile.name}.${System.nanoTime()}.tmp")
            try {
                tmpFile.writeText(content, Charsets.UTF_8)
                runCatching {
                    Files.move(
                        tmpFile.toPath(),
                        targetFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                }.recoverCatching {
                    Files.move(
                        tmpFile.toPath(),
                        targetFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                }.getOrElse {
                    targetFile.writeText(content, Charsets.UTF_8)
                }
            } finally {
                if (tmpFile.exists()) {
                    runCatching { tmpFile.delete() }
                }
            }
        }

        fun installUrlBrowserShims(rootfsDir: File) {
            val localBin = File(rootfsDir, "usr/local/bin").apply { mkdirs() }
            val primary = File(localBin, "agycli-open-url")
            primary.writeText(OPEN_URL_SHIM_SCRIPT)
            primary.setReadable(true, false)
            primary.setExecutable(true, false)

            for (alias in BROWSER_SHIM_NAMES) {
                val aliasFile = File(localBin, alias)
                val aliasPath = aliasFile.toPath()
                runCatching {
                    if (Files.isSymbolicLink(aliasPath) || aliasFile.exists()) {
                        Files.deleteIfExists(aliasPath)
                    }
                    Files.createSymbolicLink(aliasPath, Paths.get("agycli-open-url"))
                }.onFailure {
                    primary.copyTo(aliasFile, overwrite = true)
                    aliasFile.setReadable(true, false)
                    aliasFile.setExecutable(true, false)
                }
            }
        }

        fun collectHostGroupIds(statusFile: File = File("/proc/self/status")): Set<Int> {
            val gids = LinkedHashSet<Int>()
            if (statusFile.exists() && statusFile.canRead()) {
                runCatching {
                    statusFile.readLines().forEach { line ->
                        if (line.startsWith("Gid:") || line.startsWith("Groups:")) {
                            val tokens = line.substringAfter(':').trim().split(Regex("\\s+"))
                            for (tok in tokens) {
                                tok.toIntOrNull()?.takeIf { it >= 0 }?.let { gids += it }
                            }
                        }
                    }
                }
            }
            gids.addAll(FALLBACK_ANDROID_GIDS)
            return gids
        }

        fun ensureMissingGroupEntries(groupFile: File, gids: Collection<Int>) {
            groupFile.parentFile?.mkdirs()
            val existingLines = if (groupFile.exists()) {
                runCatching { groupFile.readLines() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val existingGids = HashSet<Int>()
            val existingNames = HashSet<String>()
            for (line in existingLines) {
                if (line.isBlank() || line.startsWith("#")) continue
                val parts = line.split(':')
                if (parts.size >= 3) {
                    existingNames += parts[0].trim()
                    parts[2].trim().toIntOrNull()?.let { existingGids += it }
                }
            }
            val missing = gids.distinct().filter { gid ->
                val name = "aid_$gid"
                gid > 0 && !existingGids.contains(gid) && !existingNames.contains(name)
            }
            if (missing.isEmpty()) return

            val additions = missing.joinToString("\n") { gid -> "aid_$gid:x:$gid:" } + "\n"
            val needsLeadingNewline = groupFile.exists() && groupFile.length() > 0L &&
                runCatching { !groupFile.readText().endsWith("\n") }.getOrDefault(false)
            groupFile.appendText((if (needsLeadingNewline) "\n" else "") + additions)
        }

        fun syncProxyProfile(rootfsDir: File, proxyConfig: ProxyConfig) {
            val profileDir = File(rootfsDir, "etc/profile.d").apply { mkdirs() }
            val proxyScript = File(profileDir, "agyclibox_proxy.sh")
            val content = buildString {
                appendLine("# Generated by AgyCLI Box")
                if (proxyConfig.enabled) {
                    val http = proxyConfig.httpProxy.trim()
                    val https = proxyConfig.httpsProxy.trim()
                    val allProxy = proxyConfig.socksProxy.trim().ifEmpty { http }
                    val noProxy = proxyConfig.noProxy.trim()
                    if (http.isNotEmpty()) {
                        appendLine("export http_proxy='${shellEscape(http)}'")
                        appendLine("export HTTP_PROXY='${shellEscape(http)}'")
                    } else {
                        appendLine("unset http_proxy HTTP_PROXY")
                    }
                    if (https.isNotEmpty()) {
                        appendLine("export https_proxy='${shellEscape(https)}'")
                        appendLine("export HTTPS_PROXY='${shellEscape(https)}'")
                    } else {
                        appendLine("unset https_proxy HTTPS_PROXY")
                    }
                    if (allProxy.isNotEmpty()) {
                        appendLine("export all_proxy='${shellEscape(allProxy)}'")
                        appendLine("export ALL_PROXY='${shellEscape(allProxy)}'")
                    } else {
                        appendLine("unset all_proxy ALL_PROXY")
                    }
                    if (noProxy.isNotEmpty()) {
                        appendLine("export no_proxy='${shellEscape(noProxy)}'")
                        appendLine("export NO_PROXY='${shellEscape(noProxy)}'")
                    } else {
                        appendLine("unset no_proxy NO_PROXY")
                    }
                } else {
                    appendLine("unset http_proxy HTTP_PROXY https_proxy HTTPS_PROXY all_proxy ALL_PROXY no_proxy NO_PROXY")
                }
            }
            proxyScript.writeText(content)
            proxyScript.setReadable(true, false)
            proxyScript.setExecutable(true, false)

            val rootDir = File(rootfsDir, "root")
            if (rootDir.isDirectory) {
                val sourceLine = "[ -f /etc/profile.d/agyclibox_proxy.sh ] && . /etc/profile.d/agyclibox_proxy.sh"
                for (rcName in listOf(".bashrc", ".profile")) {
                    val rcFile = File(rootDir, rcName)
                    val existing = if (rcFile.exists()) runCatching { rcFile.readText() }.getOrDefault("") else ""
                    if (!existing.contains("agyclibox_proxy.sh")) {
                        rcFile.appendText("\n$sourceLine\n")
                    }
                }
            }
        }

        private fun shellEscape(value: String): String = value.replace("'", "'\\''")
    }
}
