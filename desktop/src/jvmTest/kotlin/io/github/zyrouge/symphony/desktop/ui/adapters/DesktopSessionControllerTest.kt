package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.desktop.library.DesktopLibrary
import io.github.zyrouge.symphony.desktop.library.DesktopSession
import io.github.zyrouge.symphony.desktop.library.DesktopSessionStore
import io.github.zyrouge.symphony.desktop.library.LibraryScan
import io.github.zyrouge.symphony.desktop.library.QueueSnapshot
import io.github.zyrouge.symphony.desktop.player.repoRoot
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopSessionControllerTest {
    @TempDir
    lateinit var directory: Path

    private val store by lazy { DesktopSessionStore(directory.resolve("session")) }

    @Test
    fun `failed scans never replace the last valid library and the next launch stays paused`() {
        val root = Files.createDirectory(directory.resolve("music"))
        val id = copyTrack(root)
        val initial = DesktopSession(root, QueueSnapshot(listOf(id), 0, 500))
        withSession(initial) { session, library, playback ->
            session.start(null)
            withTimeout(10_000) { session.root.first { it == root } }
            assertEquals(id, library.songs.value.single().id)
            assertFalse(playback.isPlaying.value)
            assertEquals(500L, playback.positionMillis.value)
            library.toggleFavorite(id)
            playback.setVolume(32)
            val missing = root.resolve("missing")
            session.load(missing)
            withTimeout(10_000) { session.unavailable.first { it == missing } }
            assertEquals(root, session.root.value)
            assertEquals(listOf(id), playback.queue.value)
            assertFalse(library.isScanning.value)
        }
        assertEquals(initial.copy(favorites = setOf(id), volume = 32), store.load())
    }

    @Test
    fun `newer folder wins over a slow scan and startup argument overrides the saved directory`() {
        val saved = Files.createDirectory(directory.resolve("saved"))
        val first = Files.createDirectory(directory.resolve("first"))
        val second = Files.createDirectory(directory.resolve("second"))
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val scan: suspend (Path) -> LibraryScan = { root ->
            if (root == first) {
                entered.complete(Unit)
                release.await(10, TimeUnit.SECONDS)
            }
            DesktopLibrary.scan(root)
        }
        withSession(DesktopSession(saved), scan = scan) { session, library, _ ->
            try {
                session.start(first)
                withTimeout(5000) { entered.await() }
                session.load(second)
                withTimeout(5000) { session.root.first { it == second } }
                assertTrue(library.songs.value.isEmpty())
            } finally {
                release.countDown()
            }
        }
        assertEquals(second, store.load().root)
    }

    @Test
    fun `checkpoints persist changes and closing saves the final position`() {
        val root = Files.createDirectory(directory.resolve("music"))
        val id = copyTrack(root)
        val initial = DesktopSession(root, QueueSnapshot(listOf(id), 0, 300L))
        withSession(initial, checkpointIntervalMs = 25L) { session, library, playback ->
            session.start(null)
            withTimeout(5000) { session.root.first { it == root } }
            library.toggleFavorite(id)
            playback.setVolume(0)
            withTimeout(5000) {
                while (store.load().volume != 0) delay(10)
            }
            assertEquals(initial.copy(volume = 0, favorites = setOf(id)), store.load())
            playback.seekTo(800L)
        }
        assertEquals(800L, store.load().playback.positionMs)
    }

    @Test
    fun `selecting a different root never reuses the previous position for a namesake`() {
        val first = Files.createDirectory(directory.resolve("first"))
        val second = Files.createDirectory(directory.resolve("second"))
        val id = copyTrack(first)
        val namesake = copyTrack(second)
        val initial = DesktopSession(first, QueueSnapshot(listOf(id), 0, 500L), setOf(id), 37)
        withSession(initial) { session, library, playback ->
            session.start(null)
            withTimeout(5000) { session.root.first { it == first } }
            assertEquals(initial.playback, playback.snapshot())
            session.load(second)
            withTimeout(5000) { session.root.first { it == second } }
            assertEquals(namesake, library.songs.value.single().id)
            assertEquals(QueueSnapshot(), playback.snapshot())
            assertEquals(initial.favorites, library.favorites.value)
            assertFalse(playback.isPlaying.value)
        }
        assertEquals(initial.copy(root = second, playback = QueueSnapshot()), store.load())
    }

    @Test
    fun `an unexpected read error preserves the old library and clears scanning`() {
        val root = Files.createDirectory(directory.resolve("loaded"))
        val unavailable = directory.resolve("unavailable")
        val scan: suspend (Path) -> LibraryScan = { path ->
            if (path == unavailable) throw IOException("disk unavailable")
            DesktopLibrary.scan(path)
        }
        withSession(scan = scan) { session, library, _ ->
            session.load(root)
            withTimeout(5000) { session.root.first { it == root } }
            session.load(unavailable)
            withTimeout(5000) { session.unavailable.first { it == unavailable } }
            assertFalse(library.isScanning.value)
            assertEquals(root, session.root.value)
        }
        assertEquals(root, store.load().root)
    }

    @Test
    fun `closing during a scan ignores additional selections and obsolete results`() {
        val root = Files.createDirectory(directory.resolve("initial"))
        val next = Files.createDirectory(directory.resolve("next"))
        withSession { session, library, _ ->
            session.load(root)
            withTimeout(5000) { session.root.first { it == root } }
            session.load(next)
            session.close()
            session.load(next)
            assertFalse(library.isScanning.value)
            assertEquals(root, session.root.value)
        }
        assertEquals(root, store.load().root)
    }

    @Test
    fun `unmounted startup folder does not erase the checkpoint`() {
        val missing = directory.resolve("removable")
        val initial = DesktopSession(missing, QueueSnapshot(listOf("track"), 0, 12000))
        withSession(initial) { session, _, _ ->
            session.start(null)
            withTimeout(5000) { session.unavailable.first { it == missing } }
        }
        assertEquals(initial, store.load())
    }

    private fun copyTrack(root: Path) =
        Files.copy(repoRoot().resolve("app/src/test/resources/audio.mp3"), root.resolve("demo.mp3")).toString()

    private fun withSession(
        initial: DesktopSession = DesktopSession(),
        checkpointIntervalMs: Long = 10_000L,
        scan: (suspend (Path) -> LibraryScan)? = null,
        test: suspend (DesktopSessionController, DesktopUiLibraryController, DesktopUiPlaybackController) -> Unit,
    ) = runBlocking {
        assertTrue(store.save(initial))
        val saved = store.load()
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val library = DesktopUiLibraryController(scope, initialFavorites = saved.favorites)
        val playback = DesktopUiPlaybackController(library, this)
        val session = if (scan == null) {
            DesktopSessionController(this, library, playback, store, saved, checkpointIntervalMs)
        } else {
            DesktopSessionController(this, library, playback, store, saved, checkpointIntervalMs, scan)
        }
        try {
            test(session, library, playback)
        } finally {
            session.close()
            playback.close()
            scope.cancel()
        }
    }
}
