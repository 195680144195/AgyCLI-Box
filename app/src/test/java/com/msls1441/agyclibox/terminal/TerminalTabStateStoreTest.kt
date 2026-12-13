package com.msls1441.agyclibox.terminal

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.MountBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalTabStateStoreTest {

    private fun sampleContainer(
        id: String = "c1",
        mounts: List<MountBinding> = listOf(MountBinding.defaultMount()),
    ) = ContainerConfig(
        id = id,
        name = "Ubuntu $id",
        mirrorSource = MirrorSource.TUNA,
        mounts = mounts,
        rootfsInstalled = true,
    )

    @Test
    fun `add, switch, and close tabs updates active tab cleanly`() {
        val store = TerminalTabStateStore()
        val container = sampleContainer()
        val sig = TerminalTabStateStore.computeConfigSignature(container)
        store.setActiveContainer(container, isInstalled = true)

        store.addTab(TerminalTabDescriptor("t1", "c1", "Ubuntu c1", "终端 1", mountsSignature = sig))
        store.addTab(TerminalTabDescriptor("t2", "c1", "Ubuntu c1", "终端 2", mountsSignature = sig))
        assertEquals("t2", store.state.value.activeTabId)
        assertEquals(2, store.state.value.tabs.size)

        store.selectTab("t1")
        assertEquals("t1", store.state.value.activeTabId)

        val next = store.closeTab("t1")
        assertEquals("t2", next)
        assertEquals("t2", store.state.value.activeTabId)
        assertEquals(1, store.state.value.tabs.size)

        val afterLast = store.closeTab("t2")
        assertNull(afterLast)
        assertTrue(store.state.value.tabs.isEmpty())
    }

    @Test
    fun `cross-container switchTab and closeTab keep active container and tab synchronized`() {
        val store = TerminalTabStateStore()
        val c1 = sampleContainer("c1")
        val c2 = sampleContainer("c2")
        val sig1 = TerminalTabStateStore.computeConfigSignature(c1)
        val sig2 = TerminalTabStateStore.computeConfigSignature(c2)

        store.setActiveContainer(c1, isInstalled = true)
        store.addTab(TerminalTabDescriptor("t1", "c1", "Ubuntu c1", "终端 1", mountsSignature = sig1))
        store.addTab(TerminalTabDescriptor("t2", "c2", "Ubuntu c2", "终端 2", mountsSignature = sig2))

        assertEquals("t2", store.state.value.activeTabId)
        assertEquals("c2", store.state.value.activeContainerId)
        assertEquals("Ubuntu c2", store.state.value.activeContainerName)

        // Repository metadata update for c1 must NOT steal focus away from c2 tab
        val c1Modified = c1.copy(
            mounts = c1.mounts + MountBinding("m2", "/storage/emulated/0/Download/extra", "/root/extra"),
        )
        store.updateContainerMetadata(c1Modified, isInstalled = true)
        assertEquals("t2", store.state.value.activeTabId)
        assertEquals("c2", store.state.value.activeContainerId)
        assertFalse(store.state.value.hasMountChangesPendingRestart)

        // Switching back to c1's tab immediately reflects c1 and its pending mount restart
        store.selectTab("t1")
        assertEquals("t1", store.state.value.activeTabId)
        assertEquals("c1", store.state.value.activeContainerId)
        assertEquals("Ubuntu c1", store.state.value.activeContainerName)
        assertTrue(store.state.value.hasMountChangesPendingRestart)

        // Closing c1's tab falls back cleanly to c2's tab & container
        val next = store.closeTab("t1")
        assertEquals("t2", next)
        assertEquals("c2", store.state.value.activeContainerId)
        assertEquals("Ubuntu c2", store.state.value.activeContainerName)
        assertFalse(store.state.value.hasMountChangesPendingRestart)
    }

    @Test
    fun `sticky modifiers and touch scroll mode toggle as expected`() {
        val store = TerminalTabStateStore()
        assertFalse(store.state.value.ctrlSticky)
        assertFalse(store.state.value.altSticky)
        assertFalse(store.state.value.shiftSticky)
        assertEquals(TouchScrollMode.AUTO, store.state.value.touchScrollMode)

        store.toggleCtrl()
        store.toggleAlt()
        store.toggleShift()
        assertTrue(store.state.value.ctrlSticky)
        assertTrue(store.state.value.altSticky)
        assertTrue(store.state.value.shiftSticky)

        store.consumeModifiers()
        assertFalse(store.state.value.ctrlSticky)
        assertFalse(store.state.value.altSticky)
        assertFalse(store.state.value.shiftSticky)

        assertEquals(TouchScrollMode.WHEEL_LOCK, store.toggleTouchScrollMode())
        assertEquals(TouchScrollMode.AUTO, store.toggleTouchScrollMode())

        assertFalse(store.state.value.extraKeysExpanded)
        assertTrue(store.toggleExtraKeysExpanded())
        assertFalse(store.toggleExtraKeysExpanded())
    }

    @Test
    fun `newly activated container with zero tabs receives installed update and rename sync`() {
        val store = TerminalTabStateStore()
        val c1 = sampleContainer("c1")
        val c2Uninstalled = sampleContainer("c2").copy(rootfsInstalled = false)
        val sig1 = TerminalTabStateStore.computeConfigSignature(c1)

        store.setActiveContainer(c1, isInstalled = true)
        store.addTab(TerminalTabDescriptor("t1", "c1", "Ubuntu c1", "终端 1", mountsSignature = sig1))

        // Switch active container to newly created c2 (0 tabs -> activeTabId == null)
        store.setActiveContainer(c2Uninstalled, isInstalled = false)
        assertNull(store.state.value.activeTabId)
        assertNull(store.state.value.activeTab)
        assertFalse(store.state.value.isContainerInstalled)

        // When c2 finishes installation, updateContainerMetadata must update isContainerInstalled = true
        val c2Installed = c2Uninstalled.copy(rootfsInstalled = true, name = "Work Ubuntu")
        store.updateContainerMetadata(c2Installed, isInstalled = true)
        assertTrue(store.state.value.isContainerInstalled)
        assertEquals("Work Ubuntu", store.state.value.activeContainerName)

        // Renaming c1 updates its existing tab containerName without stealing focus
        val c1Renamed = c1.copy(name = "Main Dev")
        store.syncAllContainersMetadata(listOf(c1Renamed, c2Installed))
        assertEquals("Main Dev", store.state.value.tabs.single().containerName)
    }

    @Test
    fun `mount changes flag running tabs as pending restart`() {
        val store = TerminalTabStateStore()
        val initial = sampleContainer()
        val initialSig = TerminalTabStateStore.computeConfigSignature(initial)
        store.setActiveContainer(initial, isInstalled = true)
        store.addTab(TerminalTabDescriptor("t1", "c1", "Ubuntu c1", "终端 1", mountsSignature = initialSig))
        assertFalse(store.state.value.hasMountChangesPendingRestart)

        val updated = initial.copy(
            mounts = initial.mounts + MountBinding(
                id = "m2",
                hostPath = "/storage/emulated/0/Documents/code",
                guestPath = "/root/code",
                enabled = true,
            ),
        )
        store.setActiveContainer(updated, isInstalled = true)
        assertTrue(store.state.value.hasMountChangesPendingRestart)
    }

    @Test
    fun `markTabFinished records exit code and stops running flag`() {
        val store = TerminalTabStateStore()
        store.addTab(TerminalTabDescriptor("t1", "c1", "Ubuntu c1", "终端 1"))
        store.updateTabTitle("t1", "bash - agy")
        store.markTabFinished("t1", 130)

        val tab = store.state.value.tabs.single()
        assertEquals("bash - agy", tab.title)
        assertFalse(tab.isRunning)
        assertEquals(130, tab.exitCode)
    }

    @Test
    fun `removeContainerTabs clears stopped container tabs and preserves other containers`() {
        val store = TerminalTabStateStore()
        val c1 = sampleContainer("c1")
        val c2 = sampleContainer("c2")
        val sig1 = TerminalTabStateStore.computeConfigSignature(c1)
        val sig2 = TerminalTabStateStore.computeConfigSignature(c2)

        store.addTab(TerminalTabDescriptor("t1", "c1", "Ubuntu c1", "终端 1", mountsSignature = sig1))
        store.addTab(TerminalTabDescriptor("t2", "c2", "Ubuntu c2", "终端 2", mountsSignature = sig2))
        store.addTab(TerminalTabDescriptor("t3", "c2", "Ubuntu c2", "终端 3", mountsSignature = sig2))
        assertEquals("t3", store.state.value.activeTabId)

        store.removeContainerTabs("c2")
        assertEquals(1, store.state.value.tabs.size)
        assertEquals("t1", store.state.value.activeTabId)
        assertEquals("c1", store.state.value.activeContainerId)

        store.removeContainerTabs("c1")
        assertTrue(store.state.value.tabs.isEmpty())
        assertNull(store.state.value.activeTabId)
    }
}
