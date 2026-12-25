package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.ui.model.UiPlaylist
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DesktopUiLibraryPlaylistTest {
    @Test
    fun `failed edits never publish uncommitted playlists and can be retried`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val old = UiPlaylist("local-0", "Saved", listOf("a", "b", "a"), isLocal = false)
            var committed = listOf(old)
            var writable = false
            lateinit var library: DesktopUiLibraryController
            library = DesktopUiLibraryController(
                scope = scope,
                initialPlaylists = committed,
                onPlaylistsChanged = { candidate ->
                    // 写入回调尚未返回时，公开的状态必须还是上一次成功保存的内容。
                    assertEquals(committed, library.playlists.value)
                    if (writable) committed = candidate
                    writable
                },
            )
            assertFalse(library.createPlaylist("Retry", old.trackIds))
            assertFalse(library.renamePlaylist(old.id, "Renamed"))
            assertFalse(library.updatePlaylistSongs(old.id, listOf("a")))
            assertFalse(library.deletePlaylist(old.id))
            assertEquals(listOf(old), library.playlists.value)
            writable = true
            assertTrue(library.createPlaylist("Retry", old.trackIds))
            assertEquals("local-1", library.playlists.value.last().id)
            assertTrue(library.renamePlaylist(old.id, "Renamed"))
            assertTrue(library.updatePlaylistSongs(old.id, listOf("a")))
            assertEquals(old.copy(title = "Renamed", trackIds = listOf("a")), library.playlists.value.first())
            assertTrue(library.deletePlaylist(old.id))
            assertEquals(committed, library.playlists.value)
            assertEquals("Retry", committed.single().title)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `stale playlist actions cannot report a successful save`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val library = DesktopUiLibraryController(scope, onPlaylistsChanged = { error("不应写入已删除的歌单") })
            assertFalse(library.renamePlaylist("missing", "old"))
            assertFalse(library.updatePlaylistSongs("missing", listOf("a")))
            assertFalse(library.deletePlaylist("missing"))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `playlists are loaded and every change is persisted`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val persisted = mutableListOf<List<UiPlaylist>>()
            val library = DesktopUiLibraryController(
                scope = scope,
                initialPlaylists = listOf(
                    UiPlaylist("local-0", "Saved", listOf("old"), isLocal = false),
                ),
                onPlaylistsChanged = persisted::add,
            )
            assertEquals("Saved", library.playlists.value.single().title)

            library.createPlaylist("Roadtrip")
            val created = library.playlists.value.last()
            assertEquals("Roadtrip", created.title)
            assertTrue(created.trackIds.isEmpty())

            library.updatePlaylistSongs(created.id, listOf("song-1", "song-2"))
            assertEquals(
                listOf("song-1", "song-2"),
                library.playlists.value.last().trackIds,
            )

            library.deletePlaylist(created.id)
            assertEquals(listOf("Saved"), library.playlists.value.map { it.title })
            assertEquals(3, persisted.size)
        } catch (error: CancellationException) {
            throw error
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `playlists can be created updated and deleted`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val library = DesktopUiLibraryController(scope)

            library.createPlaylist("Roadtrip")
            val created = library.playlists.value.single()
            assertEquals("Roadtrip", created.title)
            assertTrue(created.trackIds.isEmpty())

            library.updatePlaylistSongs(created.id, listOf("song-1", "song-2"))
            assertEquals(
                listOf("song-1", "song-2"),
                library.playlists.value.single().trackIds,
            )

            library.deletePlaylist(created.id)
            assertTrue(library.playlists.value.isEmpty())
        } catch (error: CancellationException) {
            throw error
        } finally {
            scope.cancel()
        }
    }
}
