package io.github.zyrouge.symphony.services.radio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class PlaybackServiceStartTest {
    private val request = PlaybackServiceStart<String>()
    private val published = mutableListOf<String>()
    private var starts = 0

    private fun update(value: String, playing: Boolean, running: Boolean = false) {
        request.update(value, playing, running, published::add) { starts++ }
    }

    @Test
    fun `paused restore and seek only publish regular notifications`() {
        update("暂停", false)
        update("定位", false)
        assertEquals(listOf("暂停", "定位"), published)
        assertEquals(0, starts)
        assertNull(request.take())
    }

    @Test
    fun `a synchronous service callback can already obtain the first notification`() {
        request.update("首曲", true, false, published::add) {
            assertEquals(PlaybackServiceStart.Request("首曲", true), request.take())
        }
        assertNull(request.take())
    }

    @Test
    fun `a pause while waiting replaces the first notification without restarting`() {
        update("首曲", true)
        update("下一曲", true)
        update("暂停", false)
        assertEquals(1, starts)
        assertEquals(PlaybackServiceStart.Request("暂停", false), request.take())
        assertNull(request.take())
    }

    @Test
    fun `stop before delivery cannot resurrect an old track or lose the next play`() {
        update("首曲", true)
        request.cancel()
        assertNull(request.take())
        update("第二曲", true)
        request.cancel()
        update("第三曲", true)
        assertEquals(2, starts)
        assertEquals(PlaybackServiceStart.Request("第三曲", true), request.take())
    }

    @Test
    fun `a live service receives updates without a second start`() {
        update("启动", true)
        request.take()
        update("暂停", false, running = true)
        update("继续", true, running = true)
        assertEquals(1, starts)
        assertEquals(listOf("暂停", "继续"), published)
    }

    @Test
    fun `a rejected start can be retried with a new notification`() {
        assertThrows(IllegalStateException::class.java) {
            request.update("拒绝", true, false, published::add) { error("系统拒绝启动") }
        }
        update("重试", true)
        assertEquals(1, starts)
        assertEquals(PlaybackServiceStart.Request("重试", true), request.take())
    }
}
