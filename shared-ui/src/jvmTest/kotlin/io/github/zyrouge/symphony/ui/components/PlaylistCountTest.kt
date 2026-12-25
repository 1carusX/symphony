package io.github.zyrouge.symphony.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaylistCountTest {
    private val library = setOf("a", "b")

    @Test
    fun `only missing entries require a denominator`() {
        assertEquals("0", playlistCountValue(0, 0))
        assertEquals("1", playlistCountValue(1, 1))
        assertEquals("3", playlistCountValue(3, 3))
        assertEquals("2/3", playlistCountValue(2, 3))
        assertEquals("0/3", playlistCountValue(0, 3))
        assertEquals("3", playlistCountValue(3, 2))
    }

    @Test
    fun `unresolved ids and separately retained entries give the same count`() {
        assertEquals("2/3", playlistSelectionCountValue(listOf("a", "x", "b"), library, 0))
        assertEquals("2/3", playlistSelectionCountValue(listOf("a", "b"), library, 1))
        assertEquals("0/3", playlistSelectionCountValue(emptyList(), library, 3))
    }

    @Test
    fun `duplicates survive edits and returning files restore the plain count`() {
        val saved = listOf("x", "a", "a", "x")
        val draft = saved.toMutableList()
        assertEquals("2/4", playlistSelectionCountValue(draft, library, 0))
        draft.removeAll { it == "a" }
        assertEquals("0/2", playlistSelectionCountValue(draft, library, 0))
        draft.add("b")
        assertEquals("1/3", playlistSelectionCountValue(draft, library, 0))
        assertEquals("2/4", playlistSelectionCountValue(saved, library, 0))
        assertEquals("4", playlistSelectionCountValue(saved, library + "x", 0))
    }
}
