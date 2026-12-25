package io.github.zyrouge.symphony.ui.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UiLyricsTest {
    @Test
    fun `highlight tracks seeks in both directions including before the first timestamp`() {
        val lyrics = UiLyrics(listOf(3000L to "a", 5500L to "b", 6200L to "c"), true)
        assertEquals(-1, lyrics.activeIndex(0L))
        assertEquals(0, lyrics.activeIndex(5499L))
        assertEquals(1, lyrics.activeIndex(5500L))
        assertEquals(2, lyrics.activeIndex(9000L))
        assertEquals(0, lyrics.activeIndex(3000L))
        assertEquals(-1, lyrics.copy(synced = false).activeIndex(3999L))
        assertEquals(-1, UiLyrics(emptyList(), true).activeIndex(1000L))
    }
}
