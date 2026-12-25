package io.github.zyrouge.symphony.services.groove

import java.io.IOException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ScannedSongsTest {
    @Test
    fun `overlapping tree grants parse a document once before assigning new song ids`() {
        val scan = ScannedSongs()
        val parsed = mutableListOf<String>()
        for (tree in listOf("Music", "Music/Dawn")) {
            scan.readOnce("storage", "primary:Music/Dawn/01.flac") { parsed.add(tree) }
        }
        assertEquals(listOf("Music"), parsed)
    }

    @Test
    fun `identical file names in different directories or providers remain distinct`() {
        val scan = ScannedSongs()
        val parsed = mutableListOf<String>()
        scan.readOnce("storage", "Music/Dawn/01.flac") { parsed.add("dawn") }
        scan.readOnce("storage", "Music/Dusk/01.flac") { parsed.add("dusk") }
        scan.readOnce("other", "Music/Dawn/01.flac") { parsed.add("other") }
        assertEquals(listOf("dawn", "dusk", "other"), parsed)
    }

    @Test
    fun `a repeated cache id is published once per scan and can be refreshed later`() {
        val published = mutableListOf<String>()
        for (title in listOf("Original", "Updated")) {
            val scan = ScannedSongs()
            for (document in listOf("first", "second")) {
                scan.readOnce("storage", document) {
                    if (scan.firstPublication("cached-id")) published.add(title)
                }
            }
        }
        assertEquals(listOf("Original", "Updated"), published)
    }

    @Test
    fun `another grant can retry a document after a read failure`() {
        val scan = ScannedSongs()
        assertThrows(IOException::class.java) {
            scan.readOnce("storage", "track") { throw IOException() }
        }
        var reads = 0
        repeat(2) { scan.readOnce("storage", "track") { reads++ } }
        assertEquals(1, reads)
    }
}
