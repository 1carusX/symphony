package io.github.zyrouge.symphony.desktop.library

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopLyricsTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `same basename takes priority without consuming unrelated files`() {
        val track = directory.resolve("A.b.flac")
        Files.writeString(directory.resolve("A.lrc"), "other")
        assertNull(readDesktopLyrics(track, null))
        assertEquals("embedded", readDesktopLyrics(track, "embedded")?.pairs?.single()?.second)
        Files.writeString(directory.resolve("A.b.lrc"), "[00:12.45]sidecar")
        assertEquals(12450L to "sidecar", readDesktopLyrics(track, "embedded")?.pairs?.single())
    }

    @Test
    fun `damaged blank and oversized sidecars fall back to tags`() {
        val track = directory.resolve("a.mp3")
        val sidecar = directory.resolve("a.lrc")
        for (bytes in listOf(byteArrayOf(0xFF.toByte()), "  \n".toByteArray(), ByteArray(2_097_153))) {
            Files.write(sidecar, bytes)
            assertEquals("tag", readDesktopLyrics(track, "tag")?.pairs?.single()?.second)
            assertNull(readDesktopLyrics(track, null))
        }
    }
}
