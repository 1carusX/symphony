package io.github.zyrouge.symphony.ui.view

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CollectionPageTest {
    private val ids = listOf("A", "B", "A")

    @Test
    fun `only the selected duplicate is highlighted in the playing collection`() {
        assertEquals(2, playingCollectionIndex(ids, ids.toList(), 2))
        assertEquals(0, playingCollectionIndex(ids, ids, 0))
    }

    @Test
    fun `changing upcoming tracks does not move the selected duplicate`() {
        assertEquals(2, playingCollectionIndex(ids, ids + "C", 2))
        assertEquals(2, playingCollectionIndex(ids + "C", ids, 2))
        assertEquals(2, playingCollectionIndex(ids + "C", ids + "D", 2))
    }

    @Test
    fun `clearing shuffled tracks keeps the original occurrence when unambiguous`() {
        val remaining = listOf("A", "A")
        assertEquals(2, playingCollectionIndex(ids, remaining, 1))
        assertEquals(0, playingCollectionIndex(ids + "A", remaining, 1))
    }

    @Test
    fun `other collections show at most one matching track`() {
        assertEquals(0, playingCollectionIndex(ids, listOf("B", "A"), 1))
        assertEquals(0, playingCollectionIndex(ids, listOf("B", "C", "A"), 2))
        assertEquals(-1, playingCollectionIndex(ids, listOf("C"), 0))
        assertEquals(-1, playingCollectionIndex(ids, ids, ids.size))
        assertEquals(-1, playingCollectionIndex(ids, emptyList(), -1))
    }
}
