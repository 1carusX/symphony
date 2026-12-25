package io.github.zyrouge.symphony.services.radio

import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RadioQueueIndexTest {
    private val original = listOf("a", "b", "c", "d")

    @Test
    fun `unshuffled queues share indices`() {
        assertEquals(2, RadioQueueOrder().originalIndex(2))
    }

    @Test
    fun `shuffled queues find the same song`() {
        val shuffled = listOf("c", "a", "d", "b")
        val saved = RadioQueue.Serialized(0, 0, original, shuffled, true)
        val order = RadioQueueOrder(saved.restoredIndices())
        assertEquals(1, order.originalIndex(3))
        assertEquals(2, order.originalIndex(0))
    }

    @Test
    fun `repeated songs map copy to copy`() {
        val withRepeats = listOf("a", "b", "a", "c")
        val shuffled = listOf("c", "a", "b", "a")
        val saved = RadioQueue.Serialized(0, 0, withRepeats, shuffled, true)
        val order = RadioQueueOrder(saved.restoredIndices())
        assertEquals(0, order.originalIndex(1))
        assertEquals(2, order.originalIndex(3))
    }

    @Test
    fun `selected repeated track survives normal play shuffle reshuffle and unshuffle`() {
        val order = RadioQueueOrder()
        var selected = order.reorder(3, 2, false)
        assertEquals(2, selected)
        repeat(50) {
            selected = order.reorder(3, selected, true)
            assertEquals(0, selected)
            assertEquals(2, order.originalIndex(selected))
            selected = order.reorder(3, selected, true)
            assertEquals(2, order.originalIndex(selected))
            selected = order.reorder(3, selected, false)
            assertEquals(2, selected)
        }
    }

    @Test
    fun `insert append and remove preserve occurrence identity`() {
        val order = RadioQueueOrder(listOf(2, 0, 1))
        order.insert(1, 2)
        assertEquals(listOf(4, 1, 2, 0, 3), order.indices)
        order.insert(5, 1)
        assertEquals(listOf(4, 1, 2, 0, 3, 5), order.indices)
        order.removeOriginal(setOf(0, 2, 5))
        assertEquals(listOf(2, 0, 1), order.indices)
    }

    @Test
    fun `persistence retains exact shuffled occurrence`() {
        val saved = RadioQueue.Serialized(
            0, 4500, listOf("a", "b", "a"), listOf("a", "a", "b"), true, listOf(2, 0, 1),
        )
        val restored = requireNotNull(RadioQueue.Serialized.parse(saved.serialize())).retainAvailable { true }
        assertEquals(saved, restored)
        assertEquals(2, RadioQueueOrder(restored.originalIndices).reorder(3, 0, false))
    }

    @Test
    fun `legacy and malformed mappings recover using occurrence order`() {
        for (suffix in listOf("", ";2,1", ";0,0,1", ";3,0,1", ";2,1,0", ";-1,0,1", ";x,0,1")) {
            val saved = requireNotNull(RadioQueue.Serialized.parse("1;4500;a,b,a;a,a,b;true" + suffix))
            assertEquals(listOf(0, 2, 1), saved.restoredIndices(), suffix)
        }
    }

    @Test
    fun `removing unavailable tracks remaps both queues without losing position`() {
        val saved = requireNotNull(RadioQueue.Serialized.parse("2;4500;x,a,b,a,y;y,x,a,b,a;true;4,0,3,2,1"))
        val retained = saved.retainAvailable { it == "a" || it == "b" }
        assertEquals(listOf("a", "b", "a"), retained.currentQueue)
        assertEquals(retained.currentQueue, retained.originalQueue)
        assertEquals(listOf(2, 1, 0), retained.originalIndices)
        assertEquals(0, retained.currentSongIndex)
        assertEquals(4500L, retained.playedDuration)
        val missing = saved.retainAvailable { it != "a" }
        assertEquals("b", missing.currentQueue[missing.currentSongIndex])
        assertEquals(0L, missing.playedDuration)
    }

    @Test
    fun `inconsistent legacy queues fall back to the displayed songs`() {
        for (original in listOf("b,a", "a,b,c")) {
            val saved = requireNotNull(RadioQueue.Serialized.parse("1;4500;$original;a,a,b;true"))
            val retained = saved.retainAvailable { true }
            assertEquals("1;4500;a,a,b;a,a,b;false", retained.serialize())
        }
    }

    @Test
    fun `missing final track and stale index reset progress instead of seeking another song`() {
        val saved = requireNotNull(RadioQueue.Serialized.parse("2;4500;a,b,a;a,a,b;true;2,0,1"))
        val retained = saved.retainAvailable { it != "b" }
        assertEquals("0;0;a,a;a,a;true;1,0", retained.serialize())
        val none = saved.retainAvailable { false }
        assertEquals(emptyList<String>(), none.currentQueue)
        assertNull(none.originalIndices)
        for (index in listOf(-1, Int.MAX_VALUE)) {
            val stale = saved.copy(currentSongIndex = index).retainAvailable { true }
            assertEquals(0, stale.currentSongIndex)
            assertEquals(0L, stale.playedDuration)
        }
    }

    @Test
    fun `mixed edits preserve a permutation of distinct queue entries`() {
        val random = Random(420)
        val source = MutableList(20) { it }
        val order = RadioQueueOrder(source.shuffled(random))
        // 用各自唯一的入队序号模拟同一首歌在播放列表里出现多次。
        val visible = order.indices!!.map(source::get).toMutableList()
        repeat(100) { step ->
            val at = random.nextInt(visible.size + 1)
            source.add(at, 100 + step)
            visible.add(at, 100 + step)
            order.insert(at, 1)
            val removed = visible.removeAt(random.nextInt(visible.size))
            order.removeOriginal(setOf(source.indexOf(removed)))
            source.remove(removed)
            assertEquals(visible, order.indices!!.map(source::get))
        }
    }
}
