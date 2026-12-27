package com.msls1441.agyclibox.engine

import android.content.Context
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.model.MountBinding
import com.msls1441.agyclibox.model.ProxyConfig
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Pure paths configuration required by [ProotCommandBuilder] to assemble a PRoot invocation.
 */
data class ProotPathsConfig(
    val prootBinaryPath: String,
    val prootLoaderPath: String? = null,
    val rootfsPath: String,
    val tmpDirPath: String,
    val fakeProcStatPath: String? = null,
    val ldLibraryPaths: List<String> = emptyList(),
)

/**
 * Fully resolved PRoot process command line, environment variables, and working directory.
 */
data class ProotLaunchSpec(
    val command: List<String>,
    val environment: Map<String, String>,
    val workingDirectory: String = "/root",
)

/**
 * Builds PRoot command-line arguments and environment maps for interactive shells
 * and non-interactive provisioning/repair/mirror scripts.
 */
object ProotCommandBuilder {

    const val DEFAULT_PATH =
        "/root/.local/bin:/root/.claude/local:/root/.npm-global/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
    const val GUEST_BROWSER_SHIM = "/usr/local/bin/agycli-open-url"

    /**
     * Formats a JVM [TimeZone] into a POSIX `TZ` specification (with inverted sign relative to
     * ISO-8601 UTC offsets, e.g. UTC+8 -> `UTC-8`, UTC-5 -> `UTC+5`, UTC+5:30 -> `UTC-5:30`)
     * so containers without `/usr/share/zoneinfo` still display the phone's local time accurately.
     */
    fun formatPosixTimezone(
        timeZone: TimeZone,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val offsetMs = timeZone.getOffset(nowMs)
        if (offsetMs == 0) return "UTC0"
        val totalMinutes = offsetMs / 60_000
        val sign = if (totalMinutes > 0) "-" else "+"
        val absMinutes = abs(totalMinutes)
        val hours = absMinutes / 60
        val mins = absMinutes % 60
        return if (mins == 0) {
            "UTC$sign$hours"
        } else {
            String.format(Locale.US, "UTC%s%d:%02d", sign, hours, mins)
        }
    }

    /**
     * Resolves the guest `TZ` environment value from the Android device's active timezone:
     * prefers the IANA zone ID when `rootfs/usr/share/zoneinfo/<id>` exists, falling back to
     * a POSIX `TZ` string otherwise.
     */
    fun resolveGuestTimezoneEnv(
        rootfsDir: File?,
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val tzId = timeZone.id?.trim().orEmpty()
        if (tzId.isNotEmpty() && !tzId.contains("..") && rootfsDir != null) {
            val zoneFile = File(rootfsDir, "usr/share/zoneinfo/$tzId")
            if (zoneFile.exists() && zoneFile.isFile) {
                return tzId
            }
        }
        return formatPosixTimezone(timeZone, nowMs)
    }

    fun buildCrossContainerSharedMount(
        filesDir: File,
        shareConfig: CrossContainerShareConfig,
        ensureHostDir: Boolean = false,
    ): MountBinding? {
        if (!shareConfig.enabled) return null
        val guest = shareConfig.guestPath.trim().ifEmpty { CrossContainerShareConfig.DEFAULT_GUEST_PATH }
        if (!guest.startsWith("/") || guest == "/" || guest.split('/').any { it == ".." }) {
            return null
        }
        val hostDir = ContainerPaths.sharedContainersDir(filesDir)
        if (ensureHostDir) {
            hostDir.mkdirs()
        }
        return MountBinding(
            id = CrossContainerShareConfig.MOUNT_ID,
            hostPath = hostDir.absolutePath,
            guestPath = guest,
            label = "多容器互通共享目录",
            enabled = true,
            readOnly = false,
            isDefault = false,
        )
    }

    val FAKE_PROC_STAT_CONTENT: String = """
        cpu  1000 0 500 8500 0 0 0 0 0 0
        cpu0 500 0 250 4250 0 0 0 0 0 0
        cpu1 500 0 250 4250 0 0 0 0 0 0
        intr 10000
        ctxt 20000
        btime 1700000000
        processes 1000
        procs_running 1
        procs_blocked 0
        softirq 5000 0 1000 0 0 0 0 0 0 0 4000
    """.trimIndent() + "\n"

    fun buildEnvironment(
        container: ContainerConfig,
        paths: ProotPathsConfig,
        proxyConfig: ProxyConfig = ProxyConfig(),
        extraEnv: Map<String, String> = emptyMap(),
        extraMounts: List<MountBinding> = emptyList(),
    ): Map<String, String> {
        val env = LinkedHashMap<String, String>()
        env["PROOT_TMP_DIR"] = paths.tmpDirPath
        if (!paths.prootLoaderPath.isNullOrBlank()) {
            env["PROOT_LOADER"] = paths.prootLoaderPath
        }
        env["PROOT_NO_SECCOMP"] = "1"
        env["LANG"] = "C.UTF-8"
        env["LC_ALL"] = "C.UTF-8"
        env["HOME"] = "/root"
        env["USER"] = "root"
        env["LOGNAME"] = "root"
        env["SHELL"] = "/bin/bash"
        env["TMPDIR"] = "/tmp"
        env["TEMP"] = "/tmp"
        env["TMP"] = "/tmp"
        env["TERM"] = "xterm-256color"
        env["PATH"] = DEFAULT_PATH
        env["BROWSER"] = GUEST_BROWSER_SHIM
        val rootfsFile = paths.rootfsPath.trim().takeIf { it.isNotEmpty() }?.let(::File)
        env["TZ"] = resolveGuestTimezoneEnv(rootfsFile)

        val nonBlankLibs = paths.ldLibraryPaths.filter { it.isNotBlank() }
        if (nonBlankLibs.isNotEmpty()) {
            env["LD_LIBRARY_PATH"] = nonBlankLibs.joinToString(File.pathSeparator)
        }

        if (proxyConfig.enabled) {
            val http = proxyConfig.httpProxy.trim()
            val https = proxyConfig.httpsProxy.trim()
            val allProxy = proxyConfig.socksProxy.trim().ifEmpty { http }
            val noProxy = proxyConfig.noProxy.trim()
            if (http.isNotEmpty()) {
                env["http_proxy"] = http
                env["HTTP_PROXY"] = http
            }
            if (https.isNotEmpty()) {
                env["https_proxy"] = https
                env["HTTPS_PROXY"] = https
            }
            if (allProxy.isNotEmpty()) {
                env["all_proxy"] = allProxy
                env["ALL_PROXY"] = allProxy
            }
            if (noProxy.isNotEmpty()) {
                env["no_proxy"] = noProxy
                env["NO_PROXY"] = noProxy
            }
        }

        extraMounts.firstOrNull {
            it.id == CrossContainerShareConfig.MOUNT_ID && it.enabled && it.guestPath.isNotBlank()
        }?.let { shared ->
            env["AGYCLI_SHARED_DIR"] = shared.guestPath.trim()
        }

        // Filter reserved PRoot/loader keys so container.envVars cannot hijack or break PRoot execution.
        for ((k, v) in container.envVars) {
            val upper = k.trim().uppercase()
            if (upper.isEmpty() ||
                upper.startsWith("PROOT_") ||
                upper == "LD_PRELOAD" ||
                upper == "LD_LIBRARY_PATH"
            ) {
                continue
            }
            env[k] = v
        }
        env.putAll(extraEnv)
        return env
    }

    fun buildCommand(
        container: ContainerConfig,
        paths: ProotPathsConfig,
        guestCommand: List<String> = listOf("/bin/bash", "--login"),
        guestWorkingDir: String = "/root",
        extraMounts: List<MountBinding> = emptyList(),
    ): List<String> {
        val args = mutableListOf(
            paths.prootBinaryPath,
            "--link2symlink",
            "-0",
            "-r",
            paths.rootfsPath,
            "-w",
            guestWorkingDir,
            "-b",
            "/dev",
            "-b",
            "/proc",
            "-b",
            "/sys",
            "-b",
            "/dev/urandom:/dev/random",
            "-b",
            "/proc/self/fd:/dev/fd",
            "-b",
            "/proc/self/fd/0:/dev/stdin",
            "-b",
            "/proc/self/fd/1:/dev/stdout",
            "-b",
            "/proc/self/fd/2:/dev/stderr",
        )

        if (paths.tmpDirPath.isNotBlank()) {
            args += "-b"
            args += "${paths.tmpDirPath}:/dev/shm"
        }

        if (!paths.fakeProcStatPath.isNullOrBlank()) {
            args += "-b"
            args += "${paths.fakeProcStatPath}:/proc/stat"
        }

        val seenGuestPaths = HashSet<String>()
        for (mount in container.mounts + extraMounts) {
            if (!mount.enabled) continue
            val host = mount.hostPath.trim()
            val guest = mount.guestPath.trim()
            if (host.isEmpty() || guest.isEmpty()) continue
            if (seenGuestPaths.add(guest)) {
                args += "-b"
                args += mount.copy(hostPath = host, guestPath = guest).toProotBindArg()
            }
        }

        args.addAll(guestCommand)
        return args
    }

    fun buildShellLaunch(
        container: ContainerConfig,
        paths: ProotPathsConfig,
        proxyConfig: ProxyConfig = ProxyConfig(),
        guestCommand: List<String> = listOf("/bin/bash", "--login"),
        guestWorkingDir: String = "/root",
        extraEnv: Map<String, String> = emptyMap(),
        extraMounts: List<MountBinding> = emptyList(),
    ): ProotLaunchSpec {
        return ProotLaunchSpec(
            command = buildCommand(container, paths, guestCommand, guestWorkingDir, extraMounts),
            environment = buildEnvironment(container, paths, proxyConfig, extraEnv, extraMounts),
            workingDirectory = guestWorkingDir,
        )
    }

    fun buildScriptLaunch(
        container: ContainerConfig,
        paths: ProotPathsConfig,
        scriptPathInGuest: String,
        scriptArgs: List<String> = emptyList(),
        proxyConfig: ProxyConfig = ProxyConfig(),
        extraEnv: Map<String, String> = emptyMap(),
        extraMounts: List<MountBinding> = emptyList(),
    ): ProotLaunchSpec {
        val cmd = listOf("/bin/bash", scriptPathInGuest) + scriptArgs
        return buildShellLaunch(
            container = container,
            paths = paths,
            proxyConfig = proxyConfig,
            guestCommand = cmd,
            guestWorkingDir = "/root",
            extraEnv = extraEnv,
            extraMounts = extraMounts,
        )
    }

    /**
     * Convenience helper for Android callers (e.g. TerminalSessionManager) that resolves
     * nativeLibraryDir + filesDir paths from [Context] and prepares host dirs/fake /proc/stat.
     */
    fun buildAndroidShellLaunch(
        context: Context,
        container: ContainerConfig,
        proxyConfig: ProxyConfig = ProxyConfig(),
        guestCommand: List<String> = listOf("/bin/bash", "--login"),
        guestWorkingDir: String = "/root",
        extraEnv: Map<String, String> = emptyMap(),
        extraMounts: List<MountBinding> = emptyList(),
    ): ProotLaunchSpec {
        val paths = ProotBinaryResolver.preparePathsConfig(context, container)
        return buildShellLaunch(
            container = container,
            paths = paths,
            proxyConfig = proxyConfig,
            guestCommand = guestCommand,
            guestWorkingDir = guestWorkingDir,
            extraEnv = extraEnv,
            extraMounts = extraMounts,
        )
    }
}
