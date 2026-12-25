package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.desktop.library.QueueSnapshot
import io.github.zyrouge.symphony.desktop.player.AudioPlayer
import io.github.zyrouge.symphony.desktop.player.PlaybackFailure
import io.github.zyrouge.symphony.desktop.player.PlaybackState
import io.github.zyrouge.symphony.ui.contracts.UiLibraryController
import io.github.zyrouge.symphony.ui.contracts.UiLoopMode
import io.github.zyrouge.symphony.ui.model.UiAlbum
import io.github.zyrouge.symphony.ui.model.UiAlbumArtist
import io.github.zyrouge.symphony.ui.model.UiArtist
import io.github.zyrouge.symphony.ui.model.UiArtwork
import io.github.zyrouge.symphony.ui.model.UiGenre
import io.github.zyrouge.symphony.ui.model.UiMusicFolder
import io.github.zyrouge.symphony.ui.model.UiPlaylist
import io.github.zyrouge.symphony.ui.model.UiSong
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DesktopUiPlaybackControllerTest {
    @Test
    fun `restoring a queue stays silent and seeks only after starting playback`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val player = FakeAudioPlayer()
            val library = FakeLibrary(listOf(song("one", "/a").copy(durationMillis = 60_000L), song("two", "/b")))
            val controller = DesktopUiPlaybackController(library, scope, player)
            val saved = QueueSnapshot(
                listOf("two", "one"), 1, 11_000L, UiLoopMode.QUEUE, listOf(1, 0),
            )
            controller.restore(saved)
            assertEquals(saved, controller.snapshot())
            assertEquals(60_000L, controller.durationMillis.value)
            assertFalse(controller.isPlaying.value)
            controller.seekTo(17_500L)
            assertEquals(null, player.played)
            assertEquals(null, player.lastSeek)
            controller.togglePlayPause()
            assertEquals(Path.of("/a"), player.played)
            assertEquals(17_500L, player.lastSeek)
            assertTrue(controller.isPlaying.value)
            controller.setShuffleEnabled(false)
            assertEquals(listOf("one", "two"), controller.queue.value)
            assertEquals(0, controller.queueIndex.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `changing tracks discards a restored seek and stale durations`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val player = FakeAudioPlayer()
            val library = FakeLibrary(listOf(song("a", "/a").copy(durationMillis = 50L), song("b", "/b")))
            val controller = DesktopUiPlaybackController(library, scope, player)
            controller.restore(QueueSnapshot(listOf("a", "b"), 0, 90L))
            assertEquals(0L, controller.positionMillis.value)
            controller.seekTo(20L)
            controller.skipToNext()
            assertEquals(Path.of("/b"), player.played)
            assertEquals(null, player.lastSeek)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `play queue follows the selected song and updates queue actions`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val player = FakeAudioPlayer()
            val library = FakeLibrary(
                listOf(
                    song("one", "/music/one.mp3"),
                    song("two", "/music/two.mp3"),
                ),
            )
            val controller = DesktopUiPlaybackController(library, scope, player)

            controller.playQueue(listOf("one", "two"), startIndex = 0)
            assertEquals(listOf("one", "two"), controller.queue.value)
            assertEquals(0, controller.queueIndex.value)
            assertEquals(Path.of("/music/one.mp3"), player.played)
            assertEquals(true, controller.isPlaying.value)

            controller.skipToNext()
            assertEquals(1, controller.queueIndex.value)
            assertEquals(Path.of("/music/two.mp3"), player.played)

            controller.removeQueueItem(1)
            assertEquals(listOf("one"), controller.queue.value)
            assertEquals(0, controller.queueIndex.value)
            assertEquals(Path.of("/music/one.mp3"), player.played)

            controller.clearUpNext()
            assertEquals(listOf("one"), controller.queue.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `shuffle reorders around the current song and restores the original order`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val ids = (1..20).map { "s$it" }
            val controller = DesktopUiPlaybackController(
                FakeLibrary(ids.map { song(it, "/music/$it.mp3") }),
                scope,
                FakeAudioPlayer(),
            )

            controller.playQueue(ids, startIndex = 4)
            controller.setShuffleEnabled(true)
            assertTrue(controller.shuffleEnabled.value)
            assertEquals(0, controller.queueIndex.value)
            assertEquals("s5", controller.queue.value.first())
            assertEquals(ids.toSet(), controller.queue.value.toSet())
            assertNotEquals(ids, controller.queue.value)

            controller.enqueue(listOf("s21"))
            controller.removeQueueItem(controller.queue.value.indexOf("s10"))
            controller.skipToNext()
            val playing = controller.queue.value[controller.queueIndex.value]

            controller.setShuffleEnabled(false)
            assertFalse(controller.shuffleEnabled.value)
            assertEquals(ids - "s10" + "s21", controller.queue.value)
            assertEquals(playing, controller.queue.value[controller.queueIndex.value])
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `play queue sets the shuffle flag it was asked for`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val ids = listOf("one", "two", "three")
            val controller = DesktopUiPlaybackController(
                FakeLibrary(ids.map { song(it, "/music/$it.mp3") }),
                scope,
                FakeAudioPlayer(),
            )

            controller.playQueue(ids, startIndex = 0, shuffle = true)
            assertTrue(controller.shuffleEnabled.value)
            controller.clearUpNext()
            controller.setShuffleEnabled(false)
            assertEquals(1, controller.queue.value.size)

            controller.playQueue(ids, startIndex = 1, shuffle = false)
            assertFalse(controller.shuffleEnabled.value)
            assertEquals(ids, controller.queue.value)
            assertEquals(1, controller.queueIndex.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `shuffle remembers which duplicate is playing after restart and edits`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val library = FakeLibrary(listOf(song("a", "/a"), song("b", "/b")))
            val player = FakeAudioPlayer()
            val controller = DesktopUiPlaybackController(library, scope, player)
            controller.playQueue(listOf("a", "b", "a"), startIndex = 2)
            controller.setShuffleEnabled(true)
            controller.restore(controller.snapshot())
            controller.enqueue(listOf("b"))
            assertEquals(listOf("a", "b", "a", "b"), controller.originalQueue.value)
            assertEquals(2, controller.originalIndex.value)
            controller.removeQueueItem(3)
            assertEquals(listOf("a", "b", "a"), controller.originalQueue.value)
            assertEquals(2, controller.originalIndex.value)
            controller.setShuffleEnabled(false)
            assertEquals(listOf("a", "b", "a"), controller.queue.value)
            assertEquals(2, controller.queueIndex.value)
            controller.removeQueueItem(2)
            assertEquals(1, controller.queueIndex.value)
            assertEquals(PlaybackState.Idle, player.state)
            assertFalse(controller.isPlaying.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `rescanning a staged song at the same path revalidates its duration without autoplay`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val track = song("a", "/a").copy(durationMillis = 60_000L)
            val library = FakeLibrary(listOf(track))
            val player = FakeAudioPlayer()
            val controller = DesktopUiPlaybackController(library, scope, player)
            val saved = QueueSnapshot(listOf("a", "a"), 1, 42_000L, UiLoopMode.QUEUE, listOf(1, 0))
            controller.restore(saved)
            library.songs.value = listOf(track.copy(durationMillis = 50_000L))
            controller.reconcileLibrary()
            assertEquals(50_000L, controller.durationMillis.value)
            assertEquals(saved, controller.snapshot())
            library.songs.value = listOf(track.copy(durationMillis = 10_000L))
            controller.reconcileLibrary()
            assertEquals(10_000L, controller.durationMillis.value)
            assertEquals(saved.copy(positionMs = 0L), controller.snapshot())
            assertFalse(controller.isPlaying.value)
            assertEquals(null, player.played)
            controller.resume()
            assertEquals(Path.of("/a"), player.played)
            assertEquals(null, player.lastSeek)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `rescan preserves active playback until the playing file disappears`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val library = FakeLibrary(listOf(song("a", "/a"), song("b", "/b"), song("c", "/c")))
            val player = FakeAudioPlayer()
            val controller = DesktopUiPlaybackController(library, scope, player)
            controller.playQueue(listOf("a", "b", "c"), startIndex = 1)
            library.songs.value = library.songs.value.drop(1)
            controller.reconcileLibrary()
            assertEquals(0, controller.queueIndex.value)
            assertTrue(controller.isPlaying.value)
            library.songs.value = library.songs.value.drop(1)
            controller.reconcileLibrary()
            assertEquals(QueueSnapshot(listOf("c"), 0), controller.snapshot())
            assertEquals(PlaybackState.Idle, player.state)
            controller.sleepTimer.start(15, quit = true)
            controller.sleepTimer.setPauseAtEnd(true)
            library.songs.value = emptyList()
            controller.reconcileLibrary()
            assertEquals(QueueSnapshot(), controller.snapshot())
            assertEquals(null, controller.sleepTimer.running.value)
            assertFalse(controller.sleepTimer.pauseAtEnd.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `enqueue on an empty queue stages a playable song without starting audio`() = withQueue { controller, player ->
        controller.enqueue(listOf("a", "b"))
        assertEquals(QueueSnapshot(listOf("a", "b"), 0), controller.snapshot())
        assertEquals(PlaybackState.Idle, player.state)
        assertEquals(60_000L, controller.durationMillis.value)
        controller.togglePlayPause()
        assertEquals(PlaybackState.Playing(Path.of("/a")), player.state)
    }

    @Test
    fun `late selection from the previous library cannot leave the old track playing`() = withQueue { controller, player ->
        controller.playQueue(listOf("a", "gone", "b"))
        controller.seekTo(1200L)
        controller.skipToNext()
        assertEquals(PlaybackState.Idle, player.state)
        assertEquals(QueueSnapshot(listOf("a", "b"), 1), controller.snapshot())
        controller.resume()
        assertEquals(PlaybackState.Playing(Path.of("/b")), player.state)
    }

    @Test
    fun `pausing during load keeps the latest seek and discards the pending decoder`() = withQueue { controller, player ->
        player.delayStart = true
        controller.playQueue(listOf("a", "b"))
        controller.seekTo(4_000L)
        controller.seekTo(9_000L)
        assertEquals(null, player.lastSeek)
        controller.pause()
        assertEquals(PlaybackState.Idle, player.state)
        assertEquals(9_000L, controller.snapshot().positionMs)
        player.delayStart = false
        controller.resume()
        assertEquals(9_000L, player.lastSeek)
    }

    @Test
    fun `pause at song end stages the successor once without replaying the finished track`() = withQueue { controller, player ->
        controller.playQueue(listOf("a", "b"))
        controller.sleepTimer.setPauseAtEnd(true)
        player.state = PlaybackState.Ended(Path.of("/a"))
        withTimeout(3000) { controller.isPlaying.first { !it } }
        assertFalse(controller.sleepTimer.pauseAtEnd.value)
        assertEquals(QueueSnapshot(listOf("a", "b"), 1), controller.snapshot())
        assertEquals(Path.of("/a"), player.played)
        controller.resume()
        assertEquals(PlaybackState.Playing(Path.of("/b")), player.state)
        player.state = PlaybackState.Ended(Path.of("/b"))
        withTimeout(3000) { controller.isPlaying.first { !it } }
        assertEquals(QueueSnapshot(listOf("a", "b"), 0), controller.snapshot())
    }

    @Test
    fun `timer expiry at track end wins over repeat and automatic advance`() = withQueue { controller, player ->
        for (mode in UiLoopMode.entries) {
            controller.playQueue(listOf("a", "b"))
            controller.setLoopMode(mode)
            controller.sleepTimer.start(1, quit = false)
            player.state = PlaybackState.Ended(Path.of("/a"))
            controller.sleepTimer.tick(controller.sleepTimer.running.value!!.endsAt)
            assertFalse(controller.isPlaying.value, mode.name)
            assertEquals(if (mode == UiLoopMode.SONG) 0 else 1, controller.queueIndex.value)
            assertEquals(0L, controller.positionMillis.value)
        }
    }

    @Test
    fun `expiry while loading stops the decoder before requesting exit once`() {
        val statesAtExit = mutableListOf<PlaybackState>()
        val player = FakeAudioPlayer().apply { delayStart = true }
        withQueue(player, onExit = { statesAtExit += player.state }) { controller, _ ->
            controller.playQueue(listOf("a", "b"))
            controller.seekTo(8_000L)
            val timer = controller.sleepTimer
            timer.start(1, quit = true)
            val deadline = timer.running.value!!.endsAt
            timer.tick(deadline - 1)
            assertTrue(statesAtExit.isEmpty())
            timer.tick(deadline)
            timer.tick(deadline + 1)
            assertEquals(listOf(PlaybackState.Idle), statesAtExit)
            assertEquals(8_000L, controller.snapshot().positionMs)
            assertFalse(controller.isPlaying.value)
        }
    }

    @Test
    fun `stopping a library clears both timer options`() = withQueue { controller, _ ->
        controller.playQueue(listOf("a", "b"))
        controller.sleepTimer.start(15, quit = true)
        controller.sleepTimer.setPauseAtEnd(true)
        controller.stop()
        assertEquals(null, controller.sleepTimer.running.value)
        assertFalse(controller.sleepTimer.pauseAtEnd.value)
        assertEquals(QueueSnapshot(), controller.snapshot())
    }

    @Test
    fun `removing the current song after a failure does not autoplay its replacement`() = withQueue { controller, player ->
        controller.playQueue(listOf("a", "b"))
        player.state = PlaybackState.Failed(Path.of("/a"), PlaybackFailure.PlaybackError)
        withTimeout(3000) { controller.failure.first { it != null } }
        controller.removeQueueItem(0)
        assertFalse(controller.isPlaying.value)
        assertEquals(QueueSnapshot(listOf("b"), 0), controller.snapshot())
        assertEquals(null, controller.failure.value)
    }

    private fun withQueue(
        player: FakeAudioPlayer = FakeAudioPlayer(),
        onExit: () -> Unit = {},
        test: suspend (DesktopUiPlaybackController, FakeAudioPlayer) -> Unit,
    ) = runBlocking {
        val songs = listOf("a", "b").map { song(it, "/$it").copy(durationMillis = 60_000L) }
        val controller = DesktopUiPlaybackController(FakeLibrary(songs), this, player, onExit)
        try {
            test(controller, player)
        } finally {
            controller.close()
        }
    }

    private fun song(id: String, path: String) = UiSong(
        id = id,
        title = id,
        album = null,
        artists = emptySet(),
        albumArtists = emptySet(),
        genres = emptySet(),
        durationMillis = 0,
        dateModifiedMillis = 0,
        trackNumber = null,
        discNumber = null,
        path = path,
        coverKey = null,
    )

    private class FakeLibrary(songs: List<UiSong>) : UiLibraryController {
        override val isScanning = MutableStateFlow(false)
        override val songs = MutableStateFlow(songs)
        override val albums = MutableStateFlow(emptyList<UiAlbum>())
        override val artists = MutableStateFlow(emptyList<UiArtist>())
        override val albumArtists = MutableStateFlow(emptyList<UiAlbumArtist>())
        override val genres = MutableStateFlow(emptyList<UiGenre>())
        override val playlists = MutableStateFlow(emptyList<UiPlaylist>())
        override val musicFolders = MutableStateFlow(emptyList<UiMusicFolder>())
        override val favorites = MutableStateFlow<Set<String>>(emptySet())

        override fun songArtwork(songId: String) = UiArtwork.Song(songId)
        override fun albumArtwork(albumId: String) = UiArtwork.Album(albumId)
        override fun artistArtwork(name: String) = UiArtwork.Artist(name)
        override fun albumArtistArtwork(name: String) = UiArtwork.AlbumArtist(name)
        override fun playlistArtwork(playlistId: String) = UiArtwork.Playlist(playlistId)
        override fun genreArtwork(name: String) = UiArtwork.Genre(name)

        override fun createPlaylist(title: String, songIds: List<String>) = true
        override fun deletePlaylist(playlistId: String) = true
        override fun updatePlaylistSongs(playlistId: String, songIds: List<String>) = true
    }

    private class FakeAudioPlayer : AudioPlayer {
        override var state: PlaybackState = PlaybackState.Idle
        var delayStart = false
        var played: Path? = null
        var lastSeek: Long? = null

        override fun play(path: Path) {
            played = path
            state = if (delayStart) PlaybackState.Loading(path) else PlaybackState.Playing(path)
        }

        override fun pause() {
            val path = (state as? PlaybackState.Playing)?.path ?: return
            state = PlaybackState.Paused(path)
        }

        override fun resume() {
            val path = (state as? PlaybackState.Paused)?.path ?: return
            state = PlaybackState.Playing(path)
        }

        override fun stop() {
            state = PlaybackState.Idle
        }

        override fun seekTo(positionMs: Long) {
            lastSeek = positionMs
        }
        override fun setVolume(percent: Int) = Unit
        override fun positionMs() = 0L
        override fun durationMs() = 0L
        override fun close() {
            state = PlaybackState.Idle
        }
    }
}
