package com.aura.ai.agent

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CancelBusTest {

    @Before
    fun setUp() {
        CancelBus.reset()
    }

    @After
    fun tearDown() {
        CancelBus.reset()
    }

    @Test
    fun `cancel words detected in english hindi and hinglish`() {
        val words = listOf(
            "stop", "Please stop now", "ruko", "Ruko!", "bas karo",
            "cancel kar do", "band karo", "रुको", "बस करो", "बंद करो",
        )
        words.forEach { assertTrue("should detect: $it", CancelBus.looksLikeCancel(it)) }
    }

    @Test
    fun `normal instructions are not treated as cancel`() {
        val normal = listOf(
            "open youtube", "search for stop signs please",
            "volume up", "screen padho", "mother ko message bhejo",
        )
        normal.forEach { assertFalse("false positive on: $it", CancelBus.looksLikeCancel(it)) }
    }

    @Test
    fun `cancel notifies listeners exactly once`() {
        val count = AtomicInteger(0)
        val listener = CancelBus.Listener { count.incrementAndGet() }
        CancelBus.addListener(listener)
        CancelBus.cancel("test")
        CancelBus.cancel("test again")
        assertEquals(1, count.get())
        assertTrue(CancelBus.isCancelled)
        CancelBus.removeListener(listener)
    }

    @Test
    fun `checkCancelled throws after cancel`() {
        CancelBus.checkCancelled() // no throw while fresh
        CancelBus.cancel("x")
        try {
            CancelBus.checkCancelled()
            throw AssertionError("expected CancellationException")
        } catch (e: kotlinx.coroutines.CancellationException) {
            // expected
        }
    }

    @Test
    fun `reset clears cancelled and paused flags`() {
        CancelBus.cancel("x")
        CancelBus.pause()
        CancelBus.reset()
        assertFalse(CancelBus.isCancelled)
        assertFalse(CancelBus.isPaused)
        CancelBus.checkCancelled() // must not throw
    }

    @Test
    fun `pause resume toggles`() {
        CancelBus.pause()
        assertTrue(CancelBus.isPaused)
        CancelBus.resume()
        assertFalse(CancelBus.isPaused)
    }
}
