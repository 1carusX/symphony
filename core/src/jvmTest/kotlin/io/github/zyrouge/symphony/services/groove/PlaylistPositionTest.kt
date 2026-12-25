package io.github.zyrouge.symphony.services.groove

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PlaylistPositionTest {
    private val stored = listOf("A", null, "B", "A", "C")

    @Test
    fun `selecting the second copy keeps the first copy and unavailable entries`() {
        val visible = stored.filterNotNull()
        val selected = playlistSourceIndex(stored, visible, 2)
        assertEquals(3, selected)
        assertEquals(listOf("A", null, "B", "C"), stored.filterIndexed { i, _ -> i != selected })
    }

    @Test
    fun `stable sorting and reversing keep the selected occurrence`() {
        val sorted = stored.filterNotNull().sorted()
        assertEquals(listOf(0, 3, 2, 4), sorted.indices.map { playlistSourceIndex(stored, sorted, it) })
        val descending = sorted.reversed()
        assertEquals(listOf(4, 2, 3, 0), descending.indices.map {
            playlistSourceIndex(stored, descending, it, reversed = true)
        })
    }

    @Test
    fun `stale and invalid selections leave the playlist alone`() {
        assertNull(playlistSourceIndex(stored, listOf("D"), 0))
        assertNull(playlistSourceIndex(stored, listOf("A", "A", "A"), 2))
        assertNull(playlistSourceIndex(stored, listOf("A"), -1))
        assertNull(playlistSourceIndex(stored, listOf("A"), 1))
    }
}
