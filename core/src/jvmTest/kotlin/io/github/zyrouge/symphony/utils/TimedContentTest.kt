package io.github.zyrouge.symphony.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TimedContentTest {
    @Test
    fun `fractions are tenths hundredths and milliseconds`() {
        val result = TimedContent.fromLyrics("[00:02]a\n[00:05.5]b\n[00:06.05]c\n[01:22.123]d")
        assertEquals(listOf(2000L, 5500L, 6050L, 82123L), result.pairs.map { it.first })
        assertTrue(result.isSynced)
    }

    @Test
    fun `metadata BOM and CRLF do not produce extra rows`() {
        val result = TimedContent.fromLyrics("\uFEFF[ar:作者]\r\n[00:05.50]第一行\r\n[00:06.00]第二行\r\n")
        assertEquals(listOf(5500L to "第一行", 6000L to "第二行"), result.pairs)
    }

    @Test
    fun `repeated timestamps sort before combining translations and applying offset`() {
        val result = TimedContent.fromLyrics("[00:12][00:03]Hi\n[00:03]你好\n[offset:+500]")
        assertEquals(listOf(2500L to "Hi\n你好", 11500L to "Hi"), result.pairs)
        assertEquals(0L, TimedContent.fromLyrics("[offset:99]\n[00:00]x").pairs.single().first)
        assertEquals(100L, TimedContent.fromLyrics("[offset:-100]\n[00:00]x").pairs.single().first)
    }

    @Test
    fun `plain and malformed lyrics remain readable and never overflow`() {
        val lines = listOf("line 1", "", "[9999999999999999999999999:08.5]bad", "[00:07.]oops")
        val result = TimedContent.fromLyrics(lines.joinToString("\r\n"))
        assertEquals(lines, result.pairs.map { it.second })
        assertFalse(result.isSynced)
        assertTrue(TimedContent.fromLyrics("[00:01]single").isSynced)
        assertTrue(TimedContent.fromLyrics(" \n").pairs.isEmpty())
    }
}
