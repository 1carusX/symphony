package io.github.zyrouge.symphony.services.radio

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RadioQueueReadTest {
    @Test
    fun `missing and out of range songs return null`() {
        val queue = CopyOnWriteArrayList(listOf("first", "last"))
        assertEquals("first", radioSongIdAt(queue, 0))
        assertEquals("last", radioSongIdAt(queue, 1))
        for (index in listOf(Int.MIN_VALUE, -1, 2, Int.MAX_VALUE)) {
            assertNull(radioSongIdAt(queue, index))
        }
        queue.clear()
        assertNull(radioSongIdAt(queue, 0))
    }

    @Test
    fun `queue cleared at the exact read cannot crash a media session update`() {
        // 确定性复现先判断长度、再读取下标时切换队列的窗口。
        val queue = object : CopyOnWriteArrayList<String>(listOf("old")) {
            override fun get(index: Int): String {
                clear()
                return super.get(index)
            }
        }
        assertNull(radioSongIdAt(queue, 0))
    }

    @Test
    fun `reads use just one indexed access for a large queue`() {
        var reads = 0
        val queue = object : AbstractList<String>() {
            override val size = 1_000_000

            override fun get(index: Int): String {
                reads++
                assertEquals(size - 1, index)
                return "last"
            }

            override fun iterator(): Iterator<String> = error("queue traversal")
        }
        assertEquals("last", radioSongIdAt(queue, queue.lastIndex))
        assertEquals(1, reads)
    }

    @Test
    fun `concurrent clearing and reloading never expose an invalid index`() {
        val songs = listOf("a", "b", "c")
        val queue = CopyOnWriteArrayList(songs)
        val pool = Executors.newFixedThreadPool(4)
        val start = CyclicBarrier(4)
        try {
            val writer = pool.submit {
                start.await()
                repeat(20_000) {
                    queue.clear()
                    queue.addAll(songs)
                }
            }
            val readers = songs.indices.map { index ->
                pool.submit {
                    start.await()
                    repeat(20_000) {
                        val id = radioSongIdAt(queue, index)
                        if (id != null) assertEquals(songs[index], id)
                    }
                }
            }
            (readers + writer).forEach { it.get(10, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }
}
