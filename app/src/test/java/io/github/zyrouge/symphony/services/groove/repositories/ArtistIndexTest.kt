package io.github.zyrouge.symphony.services.groove.repositories

import io.github.zyrouge.symphony.services.groove.AlbumArtist
import io.github.zyrouge.symphony.services.groove.Artist
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ArtistIndexTest {
    @Test
    fun `songs sharing an album count once and a missing album does not erase earlier ones`() {
        val index = ArtistIndex(::Artist)
        val name = "River Archive"
        index.add(name, "1", "Field Notes")
        index.add(name, "2", "Field Notes")
        index.add(name, "3", "Field Notes")
        index.add(name, "3", "Field Notes")
        assertEquals(Artist(name, 1, 3), index[name])
        val original = index[name]
        index.add(name, "4", null)
        assertEquals(Artist(name, 1, 4), index[name])
        assertEquals(Artist(name, 1, 3), original)
        index.add(name, "5", "New Album")
        assertEquals(Artist(name, 2, 5), index[name])
        assertEquals(2, index.albumIds(name).size)
        assertEquals(5, index.songIds(name).size)
        assertEquals(1, index.count.value)
        assertEquals(listOf(name), index.all.value)
    }

    @Test
    fun `rescanning an album artist removes old songs albums and artwork references`() {
        val index = ArtistIndex(::AlbumArtist)
        index.add("A", "1", null)
        assertEquals(AlbumArtist("A", 0, 1), index["A"])
        index.add("B", "2", "Old")
        index.add("A", "3", "Old")
        assertEquals(2, index.count.value)
        index.reset()
        assertEquals(0, index.count.value)
        assertEquals(emptyList<String>(), index.all.value)
        assertNull(index.artworkSongId("B"))
        assertNull(index["B"])
        index.add("A", "4", "New")
        assertEquals(listOf("New"), index.albumIds("A"))
        assertEquals(listOf("4"), index.songIds("A"))
        assertEquals("4", index.artworkSongId("A"))
        assertEquals(listOf(AlbumArtist("A", 1, 1)), index.values())
    }
}
