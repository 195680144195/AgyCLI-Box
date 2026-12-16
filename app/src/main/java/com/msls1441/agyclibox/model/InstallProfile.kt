package com.msls1441.agyclibox.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Container base environment installation profile (2 streamlined tiers: Minimal & Standard).
 * Legacy values (`ULTRA_MINIMAL`, `FULL`) are transparently migrated on deserialization.
 */
@Serializable(with = InstallProfileSerializer::class)
enum class InstallProfile(
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
    val profileKey: String,
    val defaultPackages: List<String>,
) {
    MINIMAL(
        displayName = "极简安装",
        shortLabel = "极简",
        subtitle = "仅安装基础网络、解压与时区组件 (ca-certificates / curl / tar / gzip / tzdata)，体积最小、速度最快",
        profileKey = "minimal",
        defaultPackages = listOf(
            "ca-certificates",
            "curl",
            "tar",
            "gzip",
            "tzdata",
        ),
    ),
    STANDARD(
        displayName = "普通安装",
        shortLabel = "普通",
        subtitle = "预装 Node.js、npm、Python 3、Git、时区等常用开发与运行依赖，适合完整开发与各类 CLI",
        profileKey = "standard",
        defaultPackages = listOf(
            "ca-certificates",
            "curl",
            "bash",
            "git",
            "tar",
            "gzip",
            "xz-utils",
            "tzdata",
            "locales",
            "python3",
            "python3-pip",
            "nodejs",
            "npm",
        ),
    ),
}

object InstallProfileSerializer : KSerializer<InstallProfile> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("InstallProfile", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: InstallProfile) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): InstallProfile {
        return when (decoder.decodeString().trim().uppercase()) {
            "MINIMAL", "ULTRA_MINIMAL" -> InstallProfile.MINIMAL
            "STANDARD", "FULL" -> InstallProfile.STANDARD
            else -> InstallProfile.MINIMAL
        }
    }
}
