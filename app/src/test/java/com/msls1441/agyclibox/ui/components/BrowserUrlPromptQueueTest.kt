package com.msls1441.agyclibox.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserUrlPromptQueueTest {

    @Test
    fun enqueueAndDismiss_deduplicatesAndPreservesFifoOrder() {
        val queue = BrowserUrlPromptQueue()
        assertNull(queue.currentUrl.value)

        queue.enqueue("  ")
        assertNull(queue.currentUrl.value)

        queue.enqueue("https://accounts.google.com/o/oauth2/auth?client_id=1")
        queue.enqueue("https://accounts.google.com/o/oauth2/auth?client_id=1")
        queue.enqueue("https://github.com/195680144195/AgyCLI-Box")
        queue.enqueue("https://github.com/195680144195/AgyCLI-Box")

        assertEquals(
            "https://accounts.google.com/o/oauth2/auth?client_id=1",
            queue.currentUrl.value,
        )

        queue.dismissCurrent()
        assertEquals(
            "https://github.com/195680144195/AgyCLI-Box",
            queue.currentUrl.value,
        )

        queue.dismissCurrent()
        assertNull(queue.currentUrl.value)
    }

    @Test
    fun extractDisplayHost_formatsHostsAndPortsCleanly() {
        assertEquals(
            "accounts.google.com",
            BrowserUrlPromptQueue.extractDisplayHost("https://accounts.google.com/o/oauth2/v2/auth"),
        )
        assertEquals(
            "localhost:14412",
            BrowserUrlPromptQueue.extractDisplayHost("http://localhost:14412/#t=abcdef"),
        )
        assertEquals(
            "",
            BrowserUrlPromptQueue.extractDisplayHost("not a valid url"),
        )
    }
}
