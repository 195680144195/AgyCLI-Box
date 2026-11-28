package com.msls1441.agyclibox.model

import kotlinx.serialization.Serializable

/**
 * Container preinstalled package profile.
 */
@Serializable
enum class InstallProfile(
    val displayName: String,
    val subtitle: String,
    val scriptAssetName: String,
    val defaultPackages: List<String>,
) {
    ULTRA_MINIMAL(
        displayName = "极简直装 (GitHub 二进制)",
        subtitle = "仅安装 ca-certificates 与 curl，直接从 GitHub 仓库下载 agy arm64 二进制，体积最小、速度最快",
        scriptAssetName = "scripts/provision_ultra_minimal.sh",
        defaultPackages = listOf(
            "ca-certificates",
            "curl",
        ),
    ),
    MINIMAL(
        displayName = "精简安装 (Minimal)",
        subtitle = "包含 Agy CLI 运行依赖、Node.js、Python 3 与 Google Antigravity CLI",
        scriptAssetName = "scripts/provision_minimal.sh",
        defaultPackages = listOf(
            "ca-certificates",
            "curl",
            "bash",
            "coreutils",
            "grep",
            "sed",
            "tar",
            "gzip",
            "xz-utils",
            "libc-bin",
            "libstdc++6",
            "locales",
            "python3",
            "python3-pip",
            "nodejs",
            "npm",
        ),
    ),
    FULL(
        displayName = "完整安装 (Full)",
        subtitle = "包含 Agy CLI 及常用开发工具链 (Git/Python/Node/SSH/编译工具)",
        scriptAssetName = "scripts/provision_full.sh",
        defaultPackages = listOf(
            "ca-certificates",
            "curl",
            "bash",
            "git",
            "openssh-client",
            "vim",
            "nano",
            "python3",
            "python3-pip",
            "nodejs",
            "npm",
            "tmux",
            "zsh",
            "ripgrep",
            "jq",
            "htop",
            "build-essential",
        ),
    ),
}
