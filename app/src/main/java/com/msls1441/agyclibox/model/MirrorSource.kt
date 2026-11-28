package com.msls1441.agyclibox.model

import kotlinx.serialization.Serializable

/**
 * Supported APT & Ubuntu 24.04 arm64 rootfs mirror sources.
 */
@Serializable
enum class MirrorSource(
    val displayName: String,
    val aptBaseUrl: String,
    val rootfsCandidateUrls: List<String>,
) {
    TUNA(
        displayName = "清华大学 TUNA",
        aptBaseUrl = "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
        rootfsCandidateUrls = ubuntuBaseUrls("https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage") +
            "https://mirrors.tuna.tsinghua.edu.cn/lxc-images/images/ubuntu/noble/arm64/default/",
    ),
    USTC(
        displayName = "中国科大 USTC",
        aptBaseUrl = "https://mirrors.ustc.edu.cn/ubuntu-ports/",
        rootfsCandidateUrls = ubuntuBaseUrls("https://mirrors.ustc.edu.cn/ubuntu-cdimage"),
    ),
    ALIYUN(
        displayName = "阿里云 Aliyun",
        aptBaseUrl = "https://mirrors.aliyun.com/ubuntu-ports/",
        rootfsCandidateUrls = ubuntuBaseUrls("https://mirrors.aliyun.com/ubuntu-cdimage"),
    ),
    HUAWEI(
        displayName = "华为云 Huawei",
        aptBaseUrl = "https://mirrors.huaweicloud.com/ubuntu-ports/",
        rootfsCandidateUrls = ubuntuBaseUrls("https://mirrors.huaweicloud.com/ubuntu-cdimage"),
    ),
    UBUNTU_OFFICIAL(
        displayName = "Ubuntu Official",
        aptBaseUrl = "http://ports.ubuntu.com/ubuntu-ports/",
        rootfsCandidateUrls = ubuntuBaseUrls("https://cdimage.ubuntu.com"),
    ),
    CUSTOM(
        displayName = "自定义镜像 (Custom)",
        aptBaseUrl = "",
        rootfsCandidateUrls = emptyList(),
    );

    fun resolveAptBaseUrl(customUrl: String = ""): String {
        val trimmed = customUrl.trim()
        return if (this == CUSTOM && trimmed.isNotEmpty()) {
            if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        } else if (this == CUSTOM) {
            UBUNTU_OFFICIAL.aptBaseUrl
        } else {
            aptBaseUrl
        }
    }
}

private fun ubuntuBaseUrls(cdimageBase: String): List<String> = listOf(
    "$cdimageBase/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz",
    "$cdimageBase/ubuntu-base/releases/24.04/release/",
    "$cdimageBase/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.4-base-arm64.tar.gz",
    "$cdimageBase/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-arm64.tar.gz",
)
