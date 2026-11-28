package com.msls1441.agyclibox.model

import kotlinx.serialization.Serializable

/**
 * Host-to-guest directory bind mount passed to PRoot (-b hostPath:guestPath).
 */
@Serializable
data class MountBinding(
    val id: String,
    val hostPath: String,
    val guestPath: String,
    val label: String = "",
    val enabled: Boolean = true,
    val readOnly: Boolean = false,
    val isDefault: Boolean = false,
) {
    fun toProotBindArg(): String = "$hostPath:$guestPath"

    companion object {
        const val DEFAULT_ID = "default-agycli"
        const val DEFAULT_HOST_PATH = "/storage/emulated/0/Download/agycli"
        const val DEFAULT_GUEST_PATH = "/root/agycli"

        fun defaultMount(): MountBinding = MountBinding(
            id = DEFAULT_ID,
            hostPath = DEFAULT_HOST_PATH,
            guestPath = DEFAULT_GUEST_PATH,
            label = "默认共享目录 (Download/agycli)",
            enabled = true,
            readOnly = false,
            isDefault = true,
        )
    }
}
