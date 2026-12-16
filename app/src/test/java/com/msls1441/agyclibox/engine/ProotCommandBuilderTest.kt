package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.model.MountBinding
import com.msls1441.agyclibox.model.ProxyConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone

class ProotCommandBuilderTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private val samplePaths = ProotPathsConfig(
        prootBinaryPath = "/data/app/lib/arm64/libproot.so",
        prootLoaderPath = "/data/app/lib/arm64/libproot-loader.so",
        rootfsPath = "/data/user/0/com.msls1441.agyclibox/files/containers/c1/rootfs",
        tmpDirPath = "/data/user/0/com.msls1441.agyclibox/files/containers/c1/tmp",
        fakeProcStatPath = "/data/user/0/com.msls1441.agyclibox/files/containers/c1/proc_stat",
        ldLibraryPaths = listOf("/data/files/proot-libs", "/data/app/lib/arm64"),
    )

    @Test
    fun `buildShellLaunch includes required PRoot flags, env vars, and default mount`() {
        val container = ContainerConfig(
            id = "c1",
            name = "Default",
            mounts = listOf(MountBinding.defaultMount()),
        )

        val spec = ProotCommandBuilder.buildShellLaunch(container, samplePaths)

        assertEquals(samplePaths.tmpDirPath, spec.environment["PROOT_TMP_DIR"])
        assertEquals(samplePaths.prootLoaderPath, spec.environment["PROOT_LOADER"])
        assertEquals("C.UTF-8", spec.environment["LANG"])
        assertEquals("/root", spec.environment["HOME"])
        assertEquals("root", spec.environment["LOGNAME"])
        assertEquals("/bin/bash", spec.environment["SHELL"])
        assertEquals("/tmp", spec.environment["TMPDIR"])
        assertEquals("/tmp", spec.environment["TEMP"])
        assertEquals("/tmp", spec.environment["TMP"])
        assertEquals("/usr/local/bin/agycli-open-url", spec.environment["BROWSER"])
        assertEquals("xterm-256color", spec.environment["TERM"])
        assertEquals("1", spec.environment["PROOT_NO_SECCOMP"])
        assertTrue(spec.environment["LD_LIBRARY_PATH"]!!.contains("/data/files/proot-libs"))

        val cmd = spec.command
        assertEquals(samplePaths.prootBinaryPath, cmd.first())
        assertTrue(cmd.contains("--link2symlink"))
        assertTrue(cmd.contains("-0"))
        assertTrue(cmd.contains(samplePaths.rootfsPath))
        assertTrue(cmd.contains("/dev"))
        assertTrue(cmd.contains("/proc"))
        assertTrue(cmd.contains("/sys"))
        assertTrue(cmd.contains("/dev/urandom:/dev/random"))
        assertTrue(cmd.contains("/proc/self/fd:/dev/fd"))
        assertTrue(cmd.contains("/proc/self/fd/0:/dev/stdin"))
        assertTrue(cmd.contains("/proc/self/fd/1:/dev/stdout"))
        assertTrue(cmd.contains("/proc/self/fd/2:/dev/stderr"))
        assertTrue(cmd.contains("${samplePaths.tmpDirPath}:/dev/shm"))
        assertTrue(cmd.contains("${samplePaths.fakeProcStatPath}:/proc/stat"))
        assertTrue(cmd.contains("/storage/emulated/0/Download/agycli:/root/agycli"))
        assertEquals(listOf("/bin/bash", "--login"), cmd.takeLast(2))
    }

    @Test
    fun `buildShellLaunch omits LD_LIBRARY_PATH when ldLibraryPaths is empty`() {
        val container = ContainerConfig(
            id = "c1",
            name = "Default",
            mounts = listOf(MountBinding.defaultMount()),
        )

        val nativePaths = samplePaths.copy(ldLibraryPaths = emptyList())
        val nativeSpec = ProotCommandBuilder.buildShellLaunch(container, nativePaths)
        assertFalse(nativeSpec.environment.containsKey("LD_LIBRARY_PATH"))
    }

    @Test
    fun `buildShellLaunch supports multi-custom mounts and skips disabled or duplicate guest mounts`() {
        val container = ContainerConfig(
            id = "c2",
            name = "MultiMount",
            mounts = listOf(
                MountBinding.defaultMount(),
                MountBinding(
                    id = "m-proj",
                    hostPath = "/storage/emulated/0/Projects",
                    guestPath = "/root/projects",
                    enabled = true,
                ),
                MountBinding(
                    id = "m-disabled",
                    hostPath = "/storage/emulated/0/Disabled",
                    guestPath = "/root/disabled",
                    enabled = false,
                ),
                MountBinding(
                    id = "m-dup",
                    hostPath = "/storage/emulated/0/Other",
                    guestPath = "/root/projects",
                    enabled = true,
                ),
            ),
        )

        val cmd = ProotCommandBuilder.buildCommand(container, samplePaths)
        assertTrue(cmd.contains("/storage/emulated/0/Download/agycli:/root/agycli"))
        assertTrue(cmd.contains("/storage/emulated/0/Projects:/root/projects"))
        assertFalse(cmd.contains("/storage/emulated/0/Disabled:/root/disabled"))
        assertFalse(cmd.contains("/storage/emulated/0/Other:/root/projects"))
    }

    @Test
    fun `buildEnvironment includes proxy vars only when proxy is enabled`() {
        val container = ContainerConfig(id = "c1", name = "ProxyTest")
        val disabledProxy = ProxyConfig(
            enabled = false,
            httpProxy = "http://127.0.0.1:7890",
            httpsProxy = "http://127.0.0.1:7890",
        )
        val envDisabled = ProotCommandBuilder.buildEnvironment(container, samplePaths, disabledProxy)
        assertFalse(envDisabled.containsKey("http_proxy"))
        assertFalse(envDisabled.containsKey("HTTPS_PROXY"))

        val enabledProxy = ProxyConfig(
            enabled = true,
            httpProxy = "http://127.0.0.1:7890",
            httpsProxy = "http://127.0.0.1:7891",
            socksProxy = "socks5://127.0.0.1:7890",
            noProxy = "localhost,127.0.0.1",
        )
        val envEnabled = ProotCommandBuilder.buildEnvironment(container, samplePaths, enabledProxy)
        assertEquals("http://127.0.0.1:7890", envEnabled["http_proxy"])
        assertEquals("http://127.0.0.1:7890", envEnabled["HTTP_PROXY"])
        assertEquals("http://127.0.0.1:7891", envEnabled["https_proxy"])
        assertEquals("http://127.0.0.1:7891", envEnabled["HTTPS_PROXY"])
        assertEquals("socks5://127.0.0.1:7890", envEnabled["all_proxy"])
        assertEquals("socks5://127.0.0.1:7890", envEnabled["ALL_PROXY"])
        assertEquals("localhost,127.0.0.1", envEnabled["no_proxy"])
        assertEquals("localhost,127.0.0.1", envEnabled["NO_PROXY"])

        val fallbackAllProxy = ProxyConfig(
            enabled = true,
            httpProxy = "http://127.0.0.1:7897",
            httpsProxy = "http://127.0.0.1:7897",
            socksProxy = "",
        )
        val envFallback = ProotCommandBuilder.buildEnvironment(container, samplePaths, fallbackAllProxy)
        assertEquals("http://127.0.0.1:7897", envFallback["all_proxy"])
        assertEquals("http://127.0.0.1:7897", envFallback["ALL_PROXY"])
    }

    @Test
    fun `buildScriptLaunch invokes bash with script path and arguments`() {
        val container = ContainerConfig(id = "c1", name = "ScriptTest")
        val spec = ProotCommandBuilder.buildScriptLaunch(
            container = container,
            paths = samplePaths,
            scriptPathInGuest = "/tmp/agycli-scripts/sync_mirror.sh",
            scriptArgs = listOf("https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/"),
            extraEnv = mapOf("AGY_MIRROR_URL" to "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/"),
        )

        assertEquals(
            listOf(
                "/bin/bash",
                "/tmp/agycli-scripts/sync_mirror.sh",
                "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
            ),
            spec.command.takeLast(3),
        )
        assertEquals(
            "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
            spec.environment["AGY_MIRROR_URL"],
        )
    }

    @Test
    fun `buildShellLaunch injects cross-container shared mount and AGYCLI_SHARED_DIR env var`() {
        val container = ContainerConfig(
            id = "c1",
            name = "Default",
            mounts = listOf(MountBinding.defaultMount()),
        )
        val fakeFilesDir = File("/data/user/0/com.msls1441.agyclibox/files")
        val sharedMount = ProotCommandBuilder.buildCrossContainerSharedMount(
            filesDir = fakeFilesDir,
            shareConfig = CrossContainerShareConfig(enabled = true),
            ensureHostDir = false,
        )
        assertNotNull(sharedMount)

        val spec = ProotCommandBuilder.buildShellLaunch(
            container = container,
            paths = samplePaths,
            extraMounts = listOf(sharedMount!!),
        )
        assertTrue(
            spec.command.contains("/data/user/0/com.msls1441.agyclibox/files/containers-shared:/root/containers-shared"),
        )
        assertEquals("/root/containers-shared", spec.environment["AGYCLI_SHARED_DIR"])
    }

    @Test
    fun `DEFAULT_PATH includes claude and npm-global bins and TZ is injected`() {
        assertTrue(ProotCommandBuilder.DEFAULT_PATH.contains("/root/.local/bin"))
        assertTrue(ProotCommandBuilder.DEFAULT_PATH.contains("/root/.claude/local"))
        assertTrue(ProotCommandBuilder.DEFAULT_PATH.contains("/root/.npm-global/bin"))

        val container = ContainerConfig(id = "c1", name = "TzTest")
        val env = ProotCommandBuilder.buildEnvironment(container, samplePaths)
        assertTrue(!env["TZ"].isNullOrBlank())

        // User explicit TZ override via container.envVars must win
        val overrideEnv = ProotCommandBuilder.buildEnvironment(
            container = container.copy(envVars = mapOf("TZ" to "Europe/London")),
            paths = samplePaths,
        )
        assertEquals("Europe/London", overrideEnv["TZ"])
    }

    @Test
    fun `formatPosixTimezone uses inverted POSIX sign convention and resolveGuestTimezoneEnv checks zoneinfo`() {
        val winterEpochMs = 1736899200000L // 2025-01-15T00:00:00Z (non-DST)
        assertEquals(
            "UTC-8",
            ProotCommandBuilder.formatPosixTimezone(TimeZone.getTimeZone("Asia/Shanghai"), winterEpochMs),
        )
        assertEquals(
            "UTC+5",
            ProotCommandBuilder.formatPosixTimezone(TimeZone.getTimeZone("GMT-05:00"), winterEpochMs),
        )
        assertEquals(
            "UTC-5:30",
            ProotCommandBuilder.formatPosixTimezone(TimeZone.getTimeZone("Asia/Kolkata"), winterEpochMs),
        )
        assertEquals(
            "UTC0",
            ProotCommandBuilder.formatPosixTimezone(TimeZone.getTimeZone("UTC"), winterEpochMs),
        )

        val rootfsWithoutTzdata = tempFolder.newFolder("rootfs-no-tz")
        assertEquals(
            "UTC-8",
            ProotCommandBuilder.resolveGuestTimezoneEnv(
                rootfsDir = rootfsWithoutTzdata,
                timeZone = TimeZone.getTimeZone("Asia/Shanghai"),
                nowMs = winterEpochMs,
            ),
        )

        val zoneFile = File(rootfsWithoutTzdata, "usr/share/zoneinfo/Asia/Shanghai").apply {
            parentFile!!.mkdirs()
            writeText("TZif2")
        }
        assertTrue(zoneFile.exists())
        assertEquals(
            "Asia/Shanghai",
            ProotCommandBuilder.resolveGuestTimezoneEnv(
                rootfsDir = rootfsWithoutTzdata,
                timeZone = TimeZone.getTimeZone("Asia/Shanghai"),
                nowMs = winterEpochMs,
            ),
        )
    }
}
