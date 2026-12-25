package io.github.zyrouge.symphony.services.radio

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.services.groove.Song
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RadioRecoveryInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = "radio-test-${System.nanoTime()}"
    private val context = object : ContextWrapper(target) {
        override fun getSharedPreferences(name: String, mode: Int) =
            super.getSharedPreferences(if (name == "settings") prefs else name, mode)
    }
    private val app = object : Application() {
        override fun getApplicationContext(): Context = context
    }
    private val demo = File(target.cacheDir, "$prefs.flac")
    private lateinit var symphony: Symphony
    private val radio get() = symphony.radio
    private val source = "收藏, 重复; 曲目 🎧"

    @Before
    fun setup() {
        // 只用测试 APK 自带的一秒静音样本和独立的设置文件，不扫描设备曲库。
        instrumentation.context.assets.open("audio.flac").use { input ->
            demo.outputStream().use { output -> input.copyTo(output) }
        }
        symphony = main { Symphony(app) }
        for (id in listOf("a", "b", "bad")) {
            val file = if (id == "bad") File(target.cacheDir, "$prefs.missing") else demo
            symphony.groove.song.onSong(song(id, file))
        }
        main { radio.observatory.start() }
    }

    @After
    fun teardown() {
        if (::symphony.isInitialized) {
            main {
                radio.stop()
                radio.destroy()
            }
            radio.media.looper.thread.join(10_000)
            await { symphony.settings.previousSongQueue == null }
        }
        target.deleteSharedPreferences(prefs)
        demo.delete()
    }

    @Test
    fun foregroundPauseAndSeekPersistEvenWhileTheAudioThreadIsBlocked() {
        val queue = listOf("a", "b", "a")
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val exited = CountDownLatch(1)
        radio.media.post {
            entered.countDown()
            try {
                release.await(20, TimeUnit.SECONDS)
            } finally {
                exited.countDown()
            }
        }
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            main {
                radio.shorty.playQueue(queue, Radio.PlayOptions(index = 2), source = source)
                radio.pause()
                radio.seek(420L)
            }
            await { symphony.settings.previousSongQueue?.playedDuration == 420L }
            val saved = requireNotNull(symphony.settings.previousSongQueue)
            assertEquals(source, saved.source)
            assertEquals(2, saved.currentSongIndex)
            assertEquals(queue, saved.currentQueue)
            assertEquals("写入完成前媒体线程已结束等待", 1L, exited.count)
        } finally {
            release.countDown()
        }
        await { main { radio.player?.usable == true } }
        assertFalse(main { radio.playRequested || radio.isPlaying })
        assertEquals(420L, main { radio.currentPlaybackPosition?.played })
    }

    @Test
    fun outputFailureKeepsTheQueueAndOnlyAnExplicitRetryReopensTheTrack() {
        val ids = listOf("a", "b")
        val staged = mutableListOf<String?>()
        main {
            radio.onUpdate.subscribe {
                if (it == Radio.Events.Player.Staged) staged += radio.queue.currentSongId
            }
            radio.shorty.playQueue(ids, Radio.PlayOptions(autostart = false), source = source)
        }
        await { main { radio.player?.usable == true } }
        val first = main { requireNotNull(radio.player) }
        val lateError = main { requireNotNull(first.onError) }
        val release = CountDownLatch(1)
        // 在实际启动指令前送入 Android 11 现场错误，保证不依赖模拟器本身真的崩溃。
        radio.media.post {
            release.await(15, TimeUnit.SECONDS)
            first.onMediaError(1, -19)
            first.onMediaError(100, 0)
        }
        try {
            main {
                radio.seek(380L)
                radio.resume()
                assertTrue(radio.playRequested)
                assertFalse(radio.isPlaying)
            }
        } finally {
            release.countDown()
        }
        await { main { radio.interrupted } }
        assertFalse(main { radio.isPlaying || radio.playRequested })
        assertEquals(listOf("a"), main { staged.toList() })
        val saved = main { requireNotNull(radio.snapshotQueue()) }
        assertEquals(ids, saved.currentQueue)
        assertEquals(380L, saved.playedDuration)
        assertEquals(source, saved.source)
        main {
            radio.resume()
            radio.pause()
            lateError(PlaybackFailure.Track)
        }
        await { main { radio.player?.usable == true } }
        assertNotSame(first, main { radio.player })
        assertEquals(listOf("a", "a"), main { staged.toList() })
        assertEquals(ids, main { radio.queue.currentQueue.toList() })
        assertFalse(main { radio.isPlaying || radio.playRequested })
    }

    @Test
    fun unreadableSongAdvancesOnlyOnceAndHonorsPauseAtEnd() {
        val staged = mutableListOf<String?>()
        main {
            radio.onUpdate.subscribe {
                if (it == Radio.Events.Player.Staged) staged += radio.queue.currentSongId
            }
            radio.shorty.playQueue(listOf("bad", "a", "b"), source = source)
            radio.setPauseOnCurrentSongEnd(true)
        }
        await { main { radio.queue.currentSongId == "a" && radio.player?.usable == true } }
        assertEquals(listOf("bad", "a"), main { staged.toList() })
        assertFalse(main { radio.isPlaying || radio.playRequested })
        await { symphony.settings.previousSongQueue?.currentQueue == listOf("a", "b") }
        assertEquals(source, symphony.settings.previousSongQueue?.source)
    }

    @Test
    fun failedPausedRestoreDoesNotKeepRetryingAnEmptyQueue() {
        main {
            radio.shorty.playQueue(listOf("a"), Radio.PlayOptions(autostart = false), source = source)
        }
        await { symphony.settings.previousSongQueue?.currentQueue == listOf("a") }
        main {
            radio.shorty.playQueue(listOf("bad", "bad"), Radio.PlayOptions(autostart = false))
        }
        await { main { radio.queue.isEmpty() } && symphony.settings.previousSongQueue == null }
        assertFalse(main { radio.hasPlayer || radio.isPlaying })
    }

    @Test
    fun explicitStopClearsTheSavedShuffledQueue() {
        main {
            radio.shorty.playQueue(listOf("a", "b", "a"), Radio.PlayOptions(2, false), source = source)
            radio.queue.setShuffleMode(true)
        }
        await { symphony.settings.previousSongQueue?.shuffled == true }
        val stored = requireNotNull(symphony.settings.previousSongQueue)
        assertEquals(2, stored.originalIndices?.first())
        assertEquals(source, stored.source)
        main { radio.stop() }
        await { symphony.settings.previousSongQueue == null }
        assertTrue(main { radio.queue.isEmpty() })
    }

    private fun <T> main(action: () -> T): T {
        val task = FutureTask { action() }
        instrumentation.runOnMainSync(task)
        return task.get()
    }

    private fun await(condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 15_000L
        while (!condition()) {
            assertTrue("等待播放器状态超时", SystemClock.elapsedRealtime() < end)
            SystemClock.sleep(50)
        }
    }

    private fun song(id: String, file: File) = Song(
        id = id, title = id, album = null, artists = emptySet(), composers = emptySet(),
        albumArtists = emptySet(), genres = emptySet(), trackNumber = null, trackTotal = null,
        discNumber = null, discTotal = null, date = null, year = null, duration = 1000,
        bitrate = null, samplingRate = null, channels = null, encoder = null, dateModified = 0,
        size = file.length(), coverFile = null, uri = Uri.fromFile(file), path = file.path,
    )
}
