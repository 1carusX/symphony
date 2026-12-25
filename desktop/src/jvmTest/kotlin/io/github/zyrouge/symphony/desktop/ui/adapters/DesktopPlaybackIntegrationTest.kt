package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.desktop.library.DesktopLibrary
import io.github.zyrouge.symphony.desktop.library.QueueSnapshot
import io.github.zyrouge.symphony.desktop.player.libvlcAvailable
import io.github.zyrouge.symphony.ui.contracts.UiLoopMode
import java.io.ByteArrayInputStream
import java.nio.file.Path
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopPlaybackIntegrationTest {
    @Test
    fun `restored playback seeks then restarts a duplicate and pauses at the actual end`(
        @TempDir folder: Path,
    ) = runBlocking {
        assumeTrue(libvlcAvailable(), "libvlc is not installed")
        val file = folder.resolve("静音 01.wav")
        val format = AudioFormat(16_000f, 16, 1, true, false)
        val frames = 160_000
        val silence = ByteArrayInputStream(ByteArray(frames * format.frameSize))
        AudioInputStream(silence, format, frames.toLong()).use {
            AudioSystem.write(it, AudioFileFormat.Type.WAVE, file.toFile())
        }

        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val library = DesktopUiLibraryController(scope)
        val controller = DesktopUiPlaybackController(library, this)
        try {
            library.updateTracks(DesktopLibrary.scan(folder).tracks)
            val id = library.songs.value.single().id
            val saved = QueueSnapshot(listOf(id, id), 0, 5_000L, UiLoopMode.QUEUE, listOf(1, 0))
            controller.setVolume(0)
            controller.restore(saved)
            assertFalse(controller.isPlaying.value)
            assertEquals(saved, controller.snapshot())

            // 位置必须在真实解码器中继续前进，单看恢复时的进度快照无法证明跳转成功。
            controller.resume()
            withTimeout(10_000) { controller.isPlaying.first { it } }
            withTimeout(3000) { controller.positionMillis.first { it > 5_100L } }
            controller.pause()
            assertTrue(controller.positionMillis.value in 5_100L..9_999L)
            assertFalse(controller.isPlaying.value)

            controller.playAt(1)
            withTimeout(5000) { controller.isPlaying.first { it } }
            assertTrue(controller.positionMillis.value < 5_000L)
            controller.sleepTimer.setPauseAtEnd(true)
            controller.seekTo(8_500L)
            withTimeout(8000) { controller.isPlaying.first { !it } }
            assertFalse(controller.sleepTimer.pauseAtEnd.value)
            assertNull(controller.failure.value)
            assertEquals(saved.copy(positionMs = 0L), controller.snapshot())
        } finally {
            controller.close()
            scope.cancel()
        }
    }
}
