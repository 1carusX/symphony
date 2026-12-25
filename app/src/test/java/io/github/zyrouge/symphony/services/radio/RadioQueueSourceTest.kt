package io.github.zyrouge.symphony.services.radio

import java.util.Base64
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RadioQueueSourceTest {
    private val name = "收藏; 慢歌, Live / 🎧\n夜曲 & <Demo>"
    private val encoded = Base64.getEncoder().encodeToString(name.toByteArray())

    @Test
    fun `startup keeps the original label and exact shuffled occurrence after a missing song`() {
        val stored = "1;8920;a,b,a,c;c,a,a,b;true;3,2,0,1;$encoded"
        val saved = requireNotNull(RadioQueue.Serialized.parse(stored))
        val available = saved.retainAvailable { it != "c" }
        var restored: String? = null
        QueueRestore { queue, source ->
            restored = source
            assertEquals(Radio.PlayOptions(0, false, 8920L), queue.pausedOptions())
            assertEquals(listOf(2, 0, 1), queue.originalIndices)
        }.request()(available)
        assertEquals(name, restored)
        assertEquals(stored, saved.serialize())
    }

    @Test
    fun `source also survives when there is no shuffle mapping`() {
        val stored = "0;46750;a,b;a,b;false;;$encoded"
        val saved = requireNotNull(RadioQueue.Serialized.parse(stored))
        assertEquals(stored, saved.serialize())
        assertNull(saved.originalIndices)
        QueueRestore { _, source -> assertEquals(name, source) }.request()(saved)
        QueueRestore { _, source -> assertEquals("本次点播", source) }.request("本次点播")(saved)
    }

    @Test
    fun `only the current recovery can clear an entirely unavailable queue`() {
        val gate = QueueRestore { _, _ -> error("不应恢复空队列") }
        var cleared = 0
        val empty = RadioQueue.Serialized(0, 0L, emptyList(), emptyList(), false)
        val stale = gate.request(onEmpty = { cleared++ })
        gate.cancel()
        stale(empty)
        gate.request()(null)
        assertEquals(0, cleared)
        val active = gate.request(onEmpty = { cleared++ })
        active(empty)
        active(empty)
        assertEquals(1, cleared)
    }

    @Test
    fun `old queues stay compatible and a damaged label cannot erase the queue`() {
        for (legacy in listOf("0;0;a,b;a,b;false", "0;0;a,b;b,a;true;1,0")) {
            val saved = requireNotNull(RadioQueue.Serialized.parse(legacy))
            assertEquals(legacy, saved.serialize())
            val withSlots = if (saved.shuffled) legacy else "$legacy;"
            val damaged = RadioQueue.Serialized.parse("$withSlots;!%%%")
            assertEquals(saved, damaged)
        }
    }
}
