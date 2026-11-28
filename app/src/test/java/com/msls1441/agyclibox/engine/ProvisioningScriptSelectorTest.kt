package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.InstallProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProvisioningScriptSelectorTest {

    @Test
    fun `ultra minimal profile selects provision_ultra_minimal script and minimal packages`() {
        assertEquals(listOf("ca-certificates", "curl"), InstallProfile.ULTRA_MINIMAL.defaultPackages)

        val selection = ProvisioningScriptSelector.selectProvisioningScript(
            profile = InstallProfile.ULTRA_MINIMAL,
            optionalPackages = listOf("gdb", "strace"),
            offlineAgyGuestPath = "/tmp/agy-offline/agy",
        )
        assertEquals("scripts/provision_ultra_minimal.sh", selection.assetPath)
        assertEquals("/tmp/agycli-scripts/provision_ultra_minimal.sh", selection.guestScriptPath)
        assertFalse(selection.extraEnv.containsKey("AGY_EXTRA_PACKAGES"))
        assertEquals("/tmp/agy-offline/agy", selection.extraEnv["AGY_OFFLINE_BIN"])
    }

    @Test
    fun `minimal profile selects provision_minimal script and excludes extra packages`() {
        val selection = ProvisioningScriptSelector.selectProvisioningScript(
            profile = InstallProfile.MINIMAL,
            optionalPackages = listOf("gdb", "strace"),
        )
        assertEquals("scripts/provision_minimal.sh", selection.assetPath)
        assertEquals("/tmp/agycli-scripts/provision_minimal.sh", selection.guestScriptPath)
        assertFalse(selection.extraEnv.containsKey("AGY_EXTRA_PACKAGES"))
    }

    @Test
    fun `full profile selects provision_full script and passes optional packages`() {
        val selection = ProvisioningScriptSelector.selectProvisioningScript(
            profile = InstallProfile.FULL,
            optionalPackages = listOf("golang", " rustc "),
            offlineAgyGuestPath = "/tmp/agy-offline/agy",
        )
        assertEquals("scripts/provision_full.sh", selection.assetPath)
        assertEquals("/tmp/agycli-scripts/provision_full.sh", selection.guestScriptPath)
        assertEquals("golang rustc", selection.extraEnv["AGY_EXTRA_PACKAGES"])
        assertEquals("/tmp/agy-offline/agy", selection.extraEnv["AGY_OFFLINE_BIN"])
    }

    @Test
    fun `repair and mirror sync scripts resolve expected asset paths`() {
        val repair = ProvisioningScriptSelector.selectRepairScript("/tmp/agy-offline/agy")
        assertEquals("scripts/repair_container.sh", repair.assetPath)
        assertEquals("/tmp/agycli-scripts/repair_container.sh", repair.guestScriptPath)
        assertEquals("/tmp/agy-offline/agy", repair.extraEnv["AGY_OFFLINE_BIN"])

        val mirror = ProvisioningScriptSelector.selectMirrorSyncScript("https://mirrors.aliyun.com/ubuntu-ports")
        assertEquals("scripts/sync_mirror.sh", mirror.assetPath)
        assertEquals("/tmp/agycli-scripts/sync_mirror.sh", mirror.guestScriptPath)
        assertTrue(mirror.extraEnv["AGY_MIRROR_URL"]!!.endsWith("/"))
    }
}
