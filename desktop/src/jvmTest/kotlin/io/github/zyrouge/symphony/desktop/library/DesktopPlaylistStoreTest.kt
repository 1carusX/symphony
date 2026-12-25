package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.ui.model.UiPlaylist
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopPlaylistStoreTest {
    @Test
    fun `legacy lists coexist with filenames containing line breaks`(@TempDir directory: Path) {
        val file = directory.resolve("playlists.properties")
        val old = UiPlaylist("local-0", "旧歌单", listOf("/a.mp3", "/b.flac", "/a.mp3"), isLocal = false)
        val legacy = Properties().apply {
            setProperty("playlist.ids", old.id)
            setProperty("playlist.local-0.title", old.title)
            setProperty("playlist.local-0.tracks", old.trackIds.joinToString("\n"))
        }
        Files.newOutputStream(file).use { legacy.store(it, null) }
        val store = DesktopPlaylistStore(file)
        assertEquals(listOf(old), store.load())
        val special = "/music/行\n=,末尾\\.flac"
        val added = UiPlaylist("local-1", "新增", listOf(special, "/music/b.mp3", special), isLocal = false)
        val mixed = listOf(old, added)
        assertTrue(store.save(mixed))
        assertEquals(mixed, store.load())
        val properties = Properties()
        Files.newInputStream(file).use(properties::load)
        assertTrue(properties.containsKey("playlist.local-0.tracks"))
        assertFalse(properties.containsKey("playlist.local-0.paths"))
        assertTrue(properties.containsKey("playlist.local-1.paths"))
        assertFalse(properties.containsKey("playlist.local-1.tracks"))
    }

    @Test
    fun `failed atomic replacement is reported and can be retried`(@TempDir directory: Path) {
        val file = Files.createDirectory(directory.resolve("playlists.properties"))
        val store = DesktopPlaylistStore(file)
        val playlists = listOf(UiPlaylist("local-0", "Mix", listOf("/song.mp3"), isLocal = false))
        assertFalse(store.save(playlists))
        assertTrue(Files.isDirectory(file))
        assertEquals(listOf(file), Files.list(directory).use { it.toList() })
        Files.delete(file)
        assertTrue(store.save(playlists))
        assertEquals(playlists, store.load())
    }

    @Test
    fun `playlists round trip through the store`() {
        val directory = Files.createTempDirectory("symphony-playlists")
        try {
            val store = DesktopPlaylistStore(directory.resolve("playlists.properties"))
            val playlists = listOf(
                UiPlaylist(
                    id = "local-0",
                    title = "Roadtrip",
                    trackIds = listOf("/music/a.mp3", "/music/b.mp3"),
                    isLocal = false,
                ),
                UiPlaylist(
                    id = "local-1",
                    title = "夜间",
                    trackIds = emptyList(),
                    isLocal = false,
                ),
            )

            assertTrue(store.save(playlists))

            assertEquals(playlists, store.load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a missing file loads as an empty list`() {
        val directory = Files.createTempDirectory("symphony-playlists")
        try {
            val store = DesktopPlaylistStore(directory.resolve("missing.properties"))
            assertTrue(store.load().isEmpty())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
