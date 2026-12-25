package io.github.zyrouge.symphony.desktop.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DesktopSleepTimerTest {
    private var now = 900L
    private val expirations = mutableListOf<Boolean>()
    private val timer = DesktopSleepTimer({ expirations += it }, { now })

    @Test
    fun `extend keeps remaining time and uses the latest quit flag exactly once`() {
        timer.start(15, false)
        now += 420_000L
        timer.extend(5)
        timer.setQuit(true)
        assertEquals(780_000L, timer.remaining(timer.running.value!!))
        now += 779_999L
        timer.tick()
        assertTrue(expirations.isEmpty())
        now++
        timer.tick()
        timer.tick()
        assertEquals(listOf(true), expirations)
        assertNull(timer.running.value)
    }

    @Test
    fun `replacing or cancelling a countdown disables the old deadline`() {
        timer.start(15, true)
        timer.start(30, false)
        now += 15 * 60_000L
        timer.tick()
        assertEquals(15 * 60_000L, timer.remaining(timer.running.value!!))
        timer.clear()
        now += 31 * 60_000L
        timer.tick()
        assertTrue(expirations.isEmpty())
    }

    @Test
    fun `pause at song end is independent and one shot`() {
        timer.setPauseAtEnd(true)
        timer.start(5, false)
        assertTrue(timer.consumePauseAtEnd())
        assertFalse(timer.consumePauseAtEnd())
        now += 300_000L
        timer.tick()
        assertEquals(listOf(false), expirations)
    }
}
