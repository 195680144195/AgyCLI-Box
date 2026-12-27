package com.msls1441.agyclibox.engine

import android.content.Context
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ProxyConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Executes non-interactive commands and asset scripts inside a PRoot Ubuntu container
 * and streams output lines to callers.
 */
class ProotProcessRunner(private val context: Context) {

    private val activeProcesses = ConcurrentHashMap<String, MutableSet<Process>>()

    data class ExecutionResult(
        val exitCode: Int,
        val outputLines: List<String>,
    )

    fun destroyProcessesForContainer(containerId: String) {
        val set = activeProcesses.remove(containerId) ?: return
        val snapshot = synchronized(set) { set.toList().also { set.clear() } }
        for (proc in snapshot) {
            runCatching { proc.destroyForcibly() }
        }
    }

    fun stageAssetScript(
        containerId: String,
        assetPath: String,
    ): File {
        val rootfs = ContainerPaths.rootfsDir(context.filesDir, containerId)
        val fileName = assetPath.substringAfterLast('/')
        val scriptContent = context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return ContainerRepairManager.writeTextSafelyUnderRoot(
            rootfsDir = rootfs,
            relativePath = "tmp/agycli-scripts/$fileName",
            content = scriptContent,
            executable = true,
        )
    }

    suspend fun runScript(
        container: ContainerConfig,
        selection: ProvisioningScriptSelector.ScriptSelection,
        proxyConfig: ProxyConfig = ProxyConfig(),
        scriptArgs: List<String> = emptyList(),
        onLog: ((String) -> Unit)? = null,
    ): ExecutionResult = withContext(Dispatchers.IO) {
        stageAssetScript(container.id, selection.assetPath)
        // Always stage install_agents.sh alongside provision_container.sh and repair_container.sh.
        if (selection.assetPath.endsWith("provision_container.sh") ||
            selection.assetPath.endsWith("repair_container.sh")
        ) {
            runCatching { stageAssetScript(container.id, ProvisioningScriptSelector.INSTALL_AGENTS_SCRIPT_ASSET) }
        }
        val paths = ProotBinaryResolver.preparePathsConfig(context, container)
        val launch = ProotCommandBuilder.buildScriptLaunch(
            container = container,
            paths = paths,
            scriptPathInGuest = selection.guestScriptPath,
            scriptArgs = scriptArgs,
            proxyConfig = proxyConfig,
            extraEnv = selection.extraEnv,
        )
        runLaunchSpec(launch, containerId = container.id, onLog = onLog)
    }

    suspend fun runCommand(
        container: ContainerConfig,
        guestCommand: List<String>,
        proxyConfig: ProxyConfig = ProxyConfig(),
        extraEnv: Map<String, String> = emptyMap(),
        onLog: ((String) -> Unit)? = null,
    ): ExecutionResult = withContext(Dispatchers.IO) {
        val paths = ProotBinaryResolver.preparePathsConfig(context, container)
        val launch = ProotCommandBuilder.buildShellLaunch(
            container = container,
            paths = paths,
            proxyConfig = proxyConfig,
            guestCommand = guestCommand,
            extraEnv = extraEnv,
        )
        runLaunchSpec(launch, containerId = container.id, onLog = onLog)
    }

    suspend fun runLaunchSpec(
        launch: ProotLaunchSpec,
        containerId: String? = null,
        onLog: ((String) -> Unit)? = null,
    ): ExecutionResult = withContext(Dispatchers.IO) {
        val lines = ArrayDeque<String>()
        val pb = ProcessBuilder(launch.command)
        pb.redirectErrorStream(true)
        pb.environment().clear()
        pb.environment().putAll(launch.environment)

        val process = pb.start()
        // Close stdin immediately so non-interactive commands don't leak FDs or hang waiting for input.
        runCatching { process.outputStream.close() }
        if (containerId != null) {
            activeProcesses.compute(containerId) { _, existing ->
                val set = existing ?: Collections.synchronizedSet(HashSet())
                set.add(process)
                set
            }
        }
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                runCatching { process.destroyForcibly() }
            }
        }
        try {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (lines.size >= MAX_OUTPUT_LINES) {
                        lines.removeFirst()
                    }
                    lines.addLast(line)
                    onLog?.invoke(line)
                }
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                process.waitFor(3, TimeUnit.SECONDS)
            }
            val exitCode = runCatching { process.exitValue() }.getOrDefault(-1)
            ExecutionResult(exitCode = exitCode, outputLines = lines.toList())
        } catch (ce: CancellationException) {
            runCatching { process.destroyForcibly() }
            throw ce
        } catch (t: Throwable) {
            runCatching { process.destroyForcibly() }
            throw t
        } finally {
            cancelHandle?.dispose()
            runCatching { process.inputStream.close() }
            runCatching { process.errorStream.close() }
            if (containerId != null) {
                activeProcesses.computeIfPresent(containerId) { _, set ->
                    set.remove(process)
                    if (set.isEmpty()) null else set
                }
            }
        }
    }

    companion object {
        private const val MAX_OUTPUT_LINES = 2_000
    }
}
