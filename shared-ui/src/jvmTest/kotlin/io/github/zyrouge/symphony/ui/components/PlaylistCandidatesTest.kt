package io.github.zyrouge.symphony.ui.components

import io.github.zyrouge.symphony.ui.model.UiSong
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaylistCandidatesTest {
    private val first = UiSong(
        id = "1",
        title = "Afterglow",
        album = "Field Notes",
        artists = setOf("River Archive"),
        albumArtists = emptySet(),
        genres = emptySet(),
        durationMillis = 120_000L,
        dateModifiedMillis = 0L,
        trackNumber = null,
        discNumber = null,
        path = "Afterglow.flac",
        coverKey = null,
    )
    private val second = first.copy(id = "2", title = "Bluehour", album = null)
    private val third = first.copy(id = "3", title = "Drift", artists = setOf("Daylight"))
    private val songs = listOf(first, second, third)
    private val selected = setOf("2", "3")

    @Test
    fun `selected rows never mask the sole search result`() {
        assertEquals(listOf(first), playlistCandidates(songs, selected, "  AfterGLOW "))
        assertEquals(emptyList<UiSong>(), playlistCandidates(songs, selected, "unmatched"))
    }

    @Test
    fun `matching by artist and album preserves the original order in both groups`() {
        assertEquals(listOf(second, first), playlistCandidates(songs, selected, "River"))
        assertEquals(listOf(third, first), playlistCandidates(songs, selected, "NOTES"))
        assertEquals(listOf(second, third, first), playlistCandidates(songs, selected, "   "))
    }
}
