package io.github.zyrouge.symphony.desktop.player

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class VlcjAudioPlaybackIntegrationTest {
    private val states = LinkedBlockingQueue<PlaybackState>()
    private val player = VlcjAudioPlayer(onStateChanged = { states.put(it) })

    @AfterEach
    fun closePlayer() = player.close()

    @ParameterizedTest
    @ValueSource(strings = ["audio.mp3", "audio-id3v2.3.mp3", "audio-id3v2.4.mp3"])
    fun `tagged MP3 reports one second and plays to the end`(fileName: String) {
        val fixture = playFixture(fileName)
        // 解码后是 1 秒，允许不同版本的解复用器计入少量编码填充。
        val duration = player.durationMs()
        assertTrue(duration in 900L..1_100L, "$fileName duration was $duration ms")
        awaitState(PlaybackState.Ended(fixture))
    }

    @Test
    fun localUriPreservesUnicodeSpacesAndReservedCharacters(@TempDir directory: Path) {
        assumeTrue(libvlcAvailable(), "libvlc is not installed")
        val fixture = Files.copy(
            repoRoot().resolve("app/src/test/resources/audio.flac"),
            directory.resolve("曲目 #1 100%.flac"),
        )
        player.setVolume(0)
        player.play(fixture)
        awaitState(PlaybackState.Playing(fixture))
        awaitState(PlaybackState.Ended(fixture))
    }

    @Test
    fun playsAacInsideMp4Container() {
        val fixture = playFixture("audio.m4a")
        awaitState(PlaybackState.Ended(fixture))
    }

    @Test
    fun `Ogg seek continues playing past the requested position`() {
        val fixture = playFixture("audio.ogg")
        // 引擎会立即回报请求的位置，需观察到后续进度才能排除直接跳到曲尾。
        player.seekTo(200L)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        var furthest = 0L
        while (player.state is PlaybackState.Playing && System.nanoTime() < deadline) {
            furthest = maxOf(furthest, player.positionMs())
            Thread.sleep(25)
        }
        assertTrue(furthest > 300L, "Ogg playback stopped at $furthest ms after seek")
        awaitState(PlaybackState.Ended(fixture))
    }

    @Test
    fun `pause and resume keep the loaded track`() {
        val fixture = playFixture("audio.mp3")
        player.pause()
        awaitState(PlaybackState.Paused(fixture))
        player.resume()
        awaitState(PlaybackState.Playing(fixture))
        player.stop()
        awaitState(PlaybackState.Idle)
    }

    private fun playFixture(name: String): Path {
        assumeTrue(libvlcAvailable(), "libvlc is not installed")
        val fixture = repoRoot().resolve("app/src/test/resources").resolve(name)
        player.setVolume(0)
        player.play(fixture)
        awaitState(PlaybackState.Playing(fixture))
        return fixture
    }

    private fun awaitState(expected: PlaybackState) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (true) {
            val remaining = deadline - System.nanoTime()
            val seen = states.poll(remaining, TimeUnit.NANOSECONDS)
                ?: error("never reached $expected, state=${player.state}")
            if (seen == expected) return
        }
    }
}

private val wellKnownLibvlcPaths = listOf(
    "/usr/lib/libvlc.so",
    "/usr/lib/x86_64-linux-gnu/libvlc.so.5",
    "/usr/lib/x86_64-linux-gnu/libvlc.so",
    "/usr/lib64/libvlc.so",
    "/usr/local/lib/libvlc.so",
    "/Applications/VLC.app/Contents/MacOS/lib/libvlc.dylib",
    "C:/Program Files/VideoLAN/VLC/libvlc.dll",
    "C:/Program Files (x86)/VideoLAN/VLC/libvlc.dll",
)

internal fun libvlcAvailable(): Boolean {
    if (java.lang.Boolean.getBoolean("symphony.requireVlc") || vlcLibraryDirectory() != null) return true
    return wellKnownLibvlcPaths.any { Files.exists(Path.of(it)) }
}
