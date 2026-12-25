package io.github.zyrouge.symphony.services.groove

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AndroidPlaylistPathsTest {
    private val songs = mapOf(
        "primary:Music/SymphonyQA/Dawn/01.flac" to "a",
        "primary:Music/SymphonyQA/Dusk/04.flac" to "d",
        "primary:Dawn/01.flac" to "root",
        "ABCD-1234:Music/SymphonyQA/Dawn/01.flac" to "card",
    )

    @Test
    fun `document ids from Xiaomi and standard SAF resolve the same relative entries`() {
        for (path in listOf(
            "primary:Music/SymphonyQA/Evening.m3u",
            "primary:/storage/emulated/0/Music/SymphonyQA/Evening.m3u",
            "primary:/storage/emulated/10/Music/SymphonyQA/Evening.m3u",
        )) {
            val resolver = AndroidPlaylistPaths(path, songs)
            val entries = listOf("Dawn/01.flac", "./Dusk/04.flac", "Dawn\\01.flac", "missing.mp3")
            assertEquals(listOf("a", "d", "a", null), entries.map(resolver::resolve))
        }
    }

    @Test
    fun `stored paths and explicit volumes take precedence over a matching primary entry`() {
        val resolver = AndroidPlaylistPaths("ABCD-1234:Music/SymphonyQA/list.m3u", songs)
        assertEquals("card", resolver.resolve("Dawn/01.flac"))
        assertEquals("card", resolver.resolve("/ABCD-1234/Music/SymphonyQA/Dawn/01.flac"))
        assertEquals("d", resolver.resolve("primary:Music/SymphonyQA/Dusk/04.flac"))
        assertEquals("d", resolver.resolve("/storage/emulated/0/Music/SymphonyQA/Dusk/04.flac"))
        assertEquals("root", AndroidPlaylistPaths(null, songs).resolve("Dawn/01.flac"))
    }

    @Test
    fun `relative navigation cannot escape the volume or look up a remote file`() {
        val resolver = AndroidPlaylistPaths("primary:Music/SymphonyQA/lists/Evening.m3u", songs)
        assertEquals("a", resolver.resolve("../Dawn/01.flac"))
        assertNull(resolver.resolve("../../../../Dawn/01.flac"))
        assertNull(resolver.resolve("https://example.invalid/Dawn/01.flac"))
        assertNull(resolver.resolve("content://media/123"))
        assertNull(resolver.resolve("  "))
    }

    private val first = "primary:Music/SymphonyQA/Dawn/01.flac"
    private val missing = "primary:Music/SymphonyQA/Dawn/02.flac"
    private val last = "primary:Music/SymphonyQA/Dusk/04.flac"
    private val resolver = AndroidPlaylistPaths(null, songs)
    private val pathsById = songs.entries.associate { it.value to it.key }

    @Test
    fun `confirming an unchanged selection preserves unavailable tracks until the next scan`() {
        val original = listOf(first, missing, last)
        val visible = original.mapNotNull(resolver::resolve)
        val saved = resolver.applySelection(original, visible, pathsById::get)
        assertEquals(original, saved)
        val restored = AndroidPlaylistPaths(null, songs + (missing to "b"))
        assertEquals(listOf("a", "b", "d"), saved?.map(restored::resolve))
    }

    @Test
    fun `only deselected visible tracks are removed and new selections follow existing paths`() {
        val original = listOf(missing, first, missing, last, first)
        assertEquals(
            listOf(missing, missing, last, pathsById.getValue("card")),
            resolver.applySelection(original, listOf("d", "card"), pathsById::get),
        )
        assertEquals(
            listOf(missing, missing),
            resolver.applySelection(original, emptyList(), pathsById::get),
        )
    }

    @Test
    fun `favorites and duplicates retain their original document spelling and order`() {
        val alias = "/storage/emulated/0/Music/SymphonyQA/Dawn/01.flac"
        val original = listOf(alias, missing, first)
        assertEquals(
            original + last,
            resolver.applySelection(original, listOf("a", "a", "d"), pathsById::get),
        )
        assertEquals(
            listOf(missing, first),
            resolver.applySelection(listOf(missing), listOf("a"), pathsById::get),
        )
        assertEquals(listOf(missing), resolver.applySelection(listOf(first, missing), emptyList(), pathsById::get))
    }

    @Test
    fun `an id invalidated by a concurrent scan cancels the edit instead of saving a partial list`() {
        assertNull(resolver.applySelection(listOf(first, missing, last), listOf("d", "stale"), pathsById::get))
    }
}
