package com.msls1441.agyclibox.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Serializable
enum class StartupTab(val displayName: String) {
    GUI("GUI 页面"),
    TERMINAL("终端页面"),
    CONTAINERS("容器页面"),
}

@Serializable
enum class UpdateChannel(val displayName: String) {
    STABLE("正式版"),
    BETA("测试版"),
}

@Serializable
enum class TerminalColorScheme(val displayName: String) {
    HYPEROS_DARK("HyperOS Dark"),
    HYPEROS_LIGHT("HyperOS Light"),
    ONE_DARK("One Dark"),
    NORD("Nord"),
    DRACULA("Dracula"),
    SOLARIZED_DARK("Solarized Dark"),
}

@Serializable
data class TerminalAppearance(
    val fontSizeSp: Int = 14,
    val minFontSizeSp: Int = 9,
    val maxFontSizeSp: Int = 28,
    val colorScheme: TerminalColorScheme = TerminalColorScheme.HYPEROS_DARK,
    val cursorBlink: Boolean = true,
    val scrollbackLines: Int = 4000,
    val touchScrollSpeed: Float = 1.0f,
    val showExtraKeys: Boolean = true,
    val vibrateOnKey: Boolean = false,
    val fontId: String = "builtin_default",
    val customFontName: String = "",
)

@Serializable
data class ProxyConfig(
    val enabled: Boolean = false,
    val httpProxy: String = "",
    val httpsProxy: String = "",
    val socksProxy: String = "",
    val noProxy: String = "localhost,127.0.0.1,::1",
)

/**
 * Shared directory mounted across all containers so multiple isolated PRoot instances
 * (and AI agents running inside them) can exchange files via a self-descriptive path.
 */
@Serializable
data class CrossContainerShareConfig(
    val enabled: Boolean = true,
    val guestPath: String = DEFAULT_GUEST_PATH,
) {
    companion object {
        const val MOUNT_ID = "cross-container-shared"
        const val DEFAULT_GUEST_PATH = "/root/containers-shared"
    }
}

@Serializable
data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val phantomProcessGuideAcked: Boolean = false,
    val activeContainerId: String = "default-ubuntu",
    val defaultInstallProfile: InstallProfile = InstallProfile.MINIMAL,
    val defaultMirrorSource: MirrorSource = MirrorSource.TUNA,
    val customMirrorUrl: String = "",
    val preferOfflineFallback: Boolean = false,
    val lastOfflinePackage: OfflinePackageSpec? = null,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    val keepAliveEnabled: Boolean = true,
    val wakeLockEnabled: Boolean = false,
    val wifiLockEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val liquidGlassEnabled: Boolean = true,
    val terminalAppearance: TerminalAppearance = TerminalAppearance(),
    val startupTab: StartupTab = StartupTab.TERMINAL,
    val autoLaunchAgyOnTerminalStart: Boolean = true,
    val agyLaunchArgs: String = "",
    val crossContainerShare: CrossContainerShareConfig = CrossContainerShareConfig(),
    val updateChannel: UpdateChannel? = null,
    val autoCheckUpdateOnStart: Boolean = true,
    val ignoredUpdateTag: String = "",
) {
    fun effectiveUpdateChannel(currentVersionName: String): UpdateChannel =
        updateChannel ?: if (currentVersionName.contains('-')) {
            UpdateChannel.BETA
        } else {
            UpdateChannel.STABLE
        }
}
