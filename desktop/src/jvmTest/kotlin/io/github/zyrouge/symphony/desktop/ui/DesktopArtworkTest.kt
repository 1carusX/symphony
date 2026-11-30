package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.ui.graphics.ImageBitmap
import io.github.zyrouge.symphony.desktop.player.repoRoot
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DesktopArtworkTest {
    @Test
    fun `loads embedded artwork from the shared audio fixture`() {
        val artwork = loadArtwork(repoRoot().resolve("app/src/test/resources/audio.flac"))
        assertNotNull(artwork)
    }

    @Test
    fun `artwork is decoded no larger than asked`() {
        val path = repoRoot().resolve("app/src/test/resources/audio.flac")
        val full = loadArtwork(path)!!
        val small = loadArtwork(path, maxSizePx = 16)!!
        assertTrue(maxOf(small.width, small.height) <= 16)
        assertTrue(maxOf(full.width, full.height) > 16)
    }

    @Test
    fun `decode sizes round up to a power of two up to the maximum`() {
        assertEquals(1, artworkDecodeSize(0))
        assertEquals(64, artworkDecodeSize(44))
        assertEquals(64, artworkDecodeSize(64))
        assertEquals(128, artworkDecodeSize(65))
        assertEquals(MAX_ARTWORK_PX, artworkDecodeSize(5000))
    }

    @Test
    fun `cache drops the least recently used artwork beyond its byte limit`() {
        // Each 32 x 32 bitmap takes 4 KiB; the cache holds two.
        val cache = DesktopArtworkCache(maxBytes = 8L * 1024)
        val keys = (1..3).map { DesktopArtworkCache.Key(Path.of("/music/$it.mp3"), 32) }
        cache.put(keys[0], ImageBitmap(32, 32))
        cache.put(keys[1], ImageBitmap(32, 32))
        assertNotNull(cache.get(keys[0]))
        cache.put(keys[2], ImageBitmap(32, 32))
        assertNotNull(cache.get(keys[0]))
        assertNull(cache.get(keys[1]))
        assertNotNull(cache.get(keys[2]))

        cache.markMissing(Path.of("/music/none.mp3"))
        cache.clear()
        assertNull(cache.get(keys[0]))
        assertFalse(cache.isMissing(Path.of("/music/none.mp3")))
    }
}
