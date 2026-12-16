package com.msls1441.agyclibox.engine

import android.content.Context
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ProxyConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
        val stagingDir = ContainerPaths.guestScriptsStagingDir(context.filesDir, containerId).apply {
            mkdirs()
        }
        val fileName = assetPath.substringAfterLast('/')
        val outFile = File(stagingDir, fileName)
        context.assets.open(assetPath).use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        outFile.setExecutable(true, false)
        return outFile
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
        val lines = mutableListOf<String>()
        val pb = ProcessBuilder(launch.command)
        pb.redirectErrorStream(true)
        pb.environment().clear()
        pb.environment().putAll(launch.environment)

        val process = pb.start()
        val trackedSet = containerId?.let { id ->
            activeProcesses.computeIfAbsent(id) { Collections.synchronizedSet(HashSet()) }
        }
        trackedSet?.add(process)
        try {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    lines += line
                    onLog?.invoke(line)
                }
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                process.waitFor(3, TimeUnit.SECONDS)
            }
            val exitCode = runCatching { process.exitValue() }.getOrDefault(-1)
            ExecutionResult(exitCode = exitCode, outputLines = lines)
        } catch (ce: CancellationException) {
            runCatching { process.destroyForcibly() }
            throw ce
        } catch (t: Throwable) {
            runCatching { process.destroyForcibly() }
            throw t
        } finally {
            trackedSet?.remove(process)
        }
    }
}
