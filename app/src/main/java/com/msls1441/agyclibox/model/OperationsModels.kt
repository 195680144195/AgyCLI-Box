package com.msls1441.agyclibox.model

import kotlinx.serialization.Serializable

@Serializable
enum class SetupPhase {
    IDLE,
    PREPARING,
    DOWNLOADING,
    VERIFYING,
    EXTRACTING,
    CONFIGURING_PROOT,
    PROVISIONING,
    COMPLETED,
    FAILED,
}

@Serializable
data class SetupProgress(
    val containerId: String = "",
    val phase: SetupPhase = SetupPhase.IDLE,
    val progressFraction: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val message: String = "",
    val logLine: String? = null,
    val errorMessage: String? = null,
    val isOfflineImport: Boolean = false,
)

@Serializable
data class RepairResult(
    val containerId: String,
    val success: Boolean,
    val summary: String,
    val stepsCompleted: List<String> = emptyList(),
    val logs: List<String> = emptyList(),
    val agyAvailable: Boolean = false,
    val errorMessage: String? = null,
    val durationMs: Long = 0L,
)

@Serializable
enum class OfflinePackageSourceType {
    SAF_URI,
    LOCAL_FILE,
}

/**
 * Offline component package specification for rootfs tarball + optional agy/proot offline fallback.
 */
@Serializable
data class OfflinePackageSpec(
    val sourceUriOrPath: String = "",
    val sourceType: OfflinePackageSourceType = OfflinePackageSourceType.LOCAL_FILE,
    val displayName: String = "",
    val rootfsArchivePath: String? = null,
    val agyBundlePath: String? = null,
    val prootBundlePath: String? = null,
    val expectedSha256: String? = null,
    val sizeBytes: Long = 0L,
)
