package io.github.zyrouge.symphony.services.radio

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QueueCheckpointsTest {
    private val queue = RadioQueue.Serialized(
        1, 8920L, listOf("a", "b", "a"), listOf("a", "a", "b"), true, listOf(0, 2, 1), "全部歌曲",
    )

    @Test
    fun `foreground changes write a restorable snapshot without any lifecycle callbacks`() {
        for (event in listOf(
            Radio.Events.Player.Staged, Radio.Events.Player.Seeked, Radio.Events.Player.Paused,
            Radio.Events.Queue.Modified,
        )) {
            var saved: String? = null
            runBlocking {
                val checkpoints = QueueCheckpoints(this, { queue }) { saved = it?.serialize() }
                checkpoints.onEvent(event)
                checkpoints.close()
            }
            assertEquals(queue, RadioQueue.Serialized.parse(requireNotNull(saved)), event.toString())
        }
    }

    @Test
    fun `playback ticks are throttled but an explicit seek or pause is not`() {
        val snapshots = mutableListOf<Long>()
        var position = 0L
        runBlocking {
            val checkpoints = QueueCheckpoints(this, {
                snapshots += position
                queue.copy(playedDuration = position)
            }) {}
            checkpoints.onEvent(Radio.Events.Player.Staged)
            repeat(305) {
                position += 100L
                checkpoints.onProgress(position)
            }
            checkpoints.onEvent(Radio.Events.Player.Paused)
            position = 73L
            checkpoints.onEvent(Radio.Events.Player.Seeked)
            checkpoints.onProgress(100L)
            checkpoints.close()
        }
        assertEquals(listOf(0L, 15000L, 30000L, 30500L, 73L), snapshots)
    }

    @Test
    fun `startup and a temporary empty queue cannot overwrite a previous session`() {
        var last: RadioQueue.Serialized? = queue
        var current: RadioQueue.Serialized? = null
        runBlocking {
            val checkpoints = QueueCheckpoints(this, { current }) { last = it }
            checkpoints.save()
            checkpoints.onEvent(Radio.Events.Queue.Cleared)
            current = queue.copy(currentSongIndex = -1)
            checkpoints.onEvent(Radio.Events.Queue.Modified)
            checkpoints.close()
        }
        assertEquals(queue, last)
    }

    @Test
    fun `a blocked disk does not block the caller and the last action wins even during teardown`() {
        for (clear in listOf(false, true)) {
            val writing = CountDownLatch(1)
            val release = CountDownLatch(1)
            val writes = mutableListOf<RadioQueue.Serialized?>()
            var current = queue
            runBlocking {
                val checkpoints = QueueCheckpoints(this, { current }) {
                    writing.countDown()
                    assertTrue(release.await(5, TimeUnit.SECONDS))
                    writes += it
                }
                try {
                    checkpoints.save()
                    assertTrue(writing.await(5, TimeUnit.SECONDS))
                    repeat(100) { i ->
                        current = queue.copy(playedDuration = i.toLong())
                        checkpoints.save()
                    }
                    if (clear) checkpoints.clear()
                } finally {
                    checkpoints.close()
                    release.countDown()
                }
            }
            assertEquals(2, writes.size)
            assertEquals(queue, writes.first())
            if (clear) assertNull(writes.last()) else assertEquals(current, writes.last())
        }
    }
}
