package io.github.zyrouge.symphony.services.groove

import io.github.zyrouge.symphony.services.radio.QueueRestore
import io.github.zyrouge.symphony.services.radio.Radio
import io.github.zyrouge.symphony.services.radio.RadioQueue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RescanQueueTest {
    private val a = RescanDocument("content://library/tree/a", "Music/Afterglow.flac")
    private val b = RescanDocument("content://library/tree/b", "Music/Drift.ogg")
    private val documents = mapOf("a" to a, "b" to b)
    private val newA = RescanTrack("new-a.mr", a, 120_000)
    private val newB = RescanTrack("new-b", b, 80_000)
    private val queue = RadioQueue.Serialized(
        currentSongIndex = 2,
        playedDuration = 42_000,
        originalQueue = listOf("a", "b", "a"),
        currentQueue = listOf("a", "b", "a"),
        shuffled = false,
    )

    @Test
    fun `same document survives ID changes without losing the selected occurrence`() {
        val lookedUp = mutableListOf<String>()
        val snapshot = RescanQueue(queue) { id ->
            lookedUp += id
            documents[id]
        }
        val result = snapshot.resolve(sequence {
            yield(newB)
            yield(newA)
            error("不应继续遍历无关曲目")
        })
        assertEquals(listOf("a", "b"), lookedUp)
        assertEquals("2;42000;new-a.mr,new-b,new-a.mr;new-a.mr,new-b,new-a.mr;false", result?.serialize())
        assertEquals(Radio.PlayOptions(index = 2, autostart = false, startPosition = 42_000), result?.pausedOptions())
    }

    @Test
    fun `shuffled entries retain their original positions as unavailable tracks disappear`() {
        val shuffled = queue.copy(
            currentSongIndex = 1,
            currentQueue = listOf("b", "a", "a"),
            shuffled = true,
            originalIndices = listOf(1, 2, 0),
        )
        val result = RescanQueue(shuffled, documents::get).resolve(sequenceOf(newA))
        assertEquals("0;42000;new-a.mr,new-a.mr;new-a.mr,new-a.mr;true;1,0", result?.serialize())
    }

    @Test
    fun `missing current document selects the next track or wraps silently`() {
        val middle = RescanQueue(queue.copy(currentSongIndex = 1), documents::get)
        assertEquals("1;0;new-a.mr,new-a.mr;new-a.mr,new-a.mr;false", middle.resolve(sequenceOf(newA))?.serialize())
        val last = RescanQueue(queue, documents::get)
        assertEquals("0;0;new-b;new-b;false", last.resolve(sequenceOf(newB))?.serialize())
    }

    @Test
    fun `other providers same names moved files and recycled IDs cannot take over playback`() {
        val snapshot = RescanQueue(queue, documents::get)
        val other = newA.copy(id = "a", document = a.copy(uri = "content://other/tree/a"))
        val moved = newB.copy(id = "b", document = b.copy(path = "Elsewhere/Drift.ogg"))
        assertNull(snapshot.resolve(sequenceOf(other, moved)))
        assertNull(snapshot.resolve(emptySequence()))
        assertNull(RescanQueue(queue) { null }.resolve(sequenceOf(newA, newB)))
    }

    @Test
    fun `rewritten durations and invalid seek values start at zero`() {
        for (duration in listOf(0L, 20_000L, 42_000L)) {
            val result = RescanQueue(queue, documents::get).resolve(sequenceOf(newA.copy(duration = duration)))
            assertEquals(0L, result?.playedDuration)
        }
        for (played in listOf(-1L, Int.MAX_VALUE + 1L)) {
            val snapshot = RescanQueue(queue.copy(playedDuration = played), documents::get)
            assertEquals(0L, snapshot.resolve(sequenceOf(newA.copy(duration = Long.MAX_VALUE)))?.playedDuration)
        }
    }

    @Test
    fun `a new request supersedes the startup restore and keeps its source only once`() {
        val restored = mutableListOf<Pair<RadioQueue.Serialized, String?>>()
        val gate = QueueRestore { saved, source -> restored += saved to source }
        val startup = gate.request()
        val rescan = gate.request("QARepeat")
        startup(queue)
        rescan(queue)
        rescan(queue)
        assertEquals(listOf(queue to "QARepeat"), restored)
    }

    @Test
    fun `play or stop during a scan and missing queues leave the player alone`() {
        val gate = QueueRestore { _, _ -> error("不应恢复播放器") }
        val rescan = gate.request("QARepeat")
        gate.cancel()
        rescan(queue)
        val missing = gate.request()
        missing(null)
        missing(queue)
        gate.request()(queue.copy(currentQueue = emptyList(), originalQueue = emptyList()))
    }

    @Test
    fun `unplayable repeated document is skipped without auto starting the next track`() {
        val saved = queue.retainAvailable { it != "a" }
        assertEquals(listOf("b"), saved.currentQueue)
        assertEquals(Radio.PlayOptions(index = 0, autostart = false, startPosition = 0), saved.pausedOptions())
    }
}
