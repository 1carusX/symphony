package io.github.zyrouge.symphony.services.radio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaybackFailureTest {
    @Test
    fun `a missing audio device or a dead media service never discards a file`() {
        // Android 11 实测上报 (1, -19)，服务重启也可能上报 SERVER_DIED 或 DEAD_OBJECT。
        for ((what, extra) in listOf(1 to -19, 100 to 0, 100 to -1004, 1 to -32, 1 to -110)) {
            assertEquals(PlaybackFailure.Output, playbackFailure(what, extra))
        }
    }

    @Test
    fun `a parameter rejection does not loop or advance through good tracks`() {
        assertEquals(PlaybackFailure.Output, playbackFailure(1, -22))
    }

    @Test
    fun `bad input can be skipped`() {
        for (extra in listOf(-1004, -1007, -1010, Int.MIN_VALUE)) {
            assertEquals(PlaybackFailure.Track, playbackFailure(1, extra))
        }
    }
}
