package io.github.zyrouge.symphony.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GroupSubtitleTest {
    @Test
    fun `a fitting subtitle keeps its separator and original text`() {
        val line = "2/3 首歌曲 · 4 分钟"
        assertEquals(listOf(line), groupSubtitleLines(line) { it == line })
    }

    @Test
    fun `narrow headers move the whole localized duration to the next line`() {
        assertEquals(
            listOf("2/3 首歌曲", "4 分钟"),
            groupSubtitleLines("2/3 首歌曲 · 4 分钟") { false },
        )
        assertEquals(
            listOf("12 songs", "1 h 23 min"),
            groupSubtitleLines("12 songs · 1 h 23 min") { false },
        )
    }

    @Test
    fun `single labels and embedded separators do not add empty or extra rows`() {
        for (label in listOf("", "Afterglow", "A·B", " · 2025", "A · ")) {
            assertEquals(listOf(label), groupSubtitleLines(label) { false })
        }
        assertEquals(
            listOf("A · B", "2025"),
            groupSubtitleLines("A · B · 2025") { false },
        )
    }
}
