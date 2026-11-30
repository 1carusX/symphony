package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Constraints
import java.nio.file.Path
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Image as SkiaImage

/** Longest side, in pixels, an artwork is decoded at. */
internal const val MAX_ARTWORK_PX = 1024

/** Memory the decoded artwork may take before the least recently used is dropped. */
private const val ARTWORK_CACHE_BYTES = 64L * 1024 * 1024

/**
 * Decoded artwork keyed by file and decode size, least recently used first,
 * holding at most [maxBytes] of pixels. Files without artwork are remembered
 * so they are not read again.
 */
internal class DesktopArtworkCache(private val maxBytes: Long) {
    data class Key(val path: Path, val sizePx: Int)

    private val entries = LinkedHashMap<Key, ImageBitmap>(64, 0.75f, true)
    private val missing = HashSet<Path>()
    private var bytes = 0L

    @Synchronized
    fun get(key: Key): ImageBitmap? = entries[key]

    @Synchronized
    fun isMissing(path: Path) = path in missing

    @Synchronized
    fun put(key: Key, bitmap: ImageBitmap) {
        entries.put(key, bitmap)?.let { bytes -= it.byteCount }
        bytes += bitmap.byteCount
        val eldest = entries.entries.iterator()
        while (bytes > maxBytes && entries.size > 1) {
            bytes -= eldest.next().value.byteCount
            eldest.remove()
        }
    }

    @Synchronized
    fun markMissing(path: Path) {
        missing.add(path)
    }

    @Synchronized
    fun clear() {
        entries.clear()
        missing.clear()
        bytes = 0
    }

    private val ImageBitmap.byteCount get() = width.toLong() * height * 4
}

private val artworkCache = DesktopArtworkCache(ARTWORK_CACHE_BYTES)

/** Forgets the cached artwork, so a newly loaded folder starts afresh. */
fun clearDesktopArtworkCache() = artworkCache.clear()

/**
 * Size to decode an artwork shown [displayPx] pixels wide at: the next power
 * of two, so nearby sizes share a decode, and at most [MAX_ARTWORK_PX].
 */
internal fun artworkDecodeSize(displayPx: Int): Int {
    val px = displayPx.coerceIn(1, MAX_ARTWORK_PX)
    val power = Integer.highestOneBit(px)
    return if (power == px) px else power shl 1
}

@Composable
fun DesktopArtwork(path: Path, modifier: Modifier) {
    BoxWithConstraints(modifier = modifier) {
        val displayPx = listOf(constraints.maxWidth, constraints.maxHeight)
            .filter { it != Constraints.Infinity }
            .maxOrNull() ?: MAX_ARTWORK_PX
        val key = DesktopArtworkCache.Key(path, artworkDecodeSize(displayPx))
        val bitmap by produceState(initialValue = artworkCache.get(key), key) {
            artworkCache.get(key)?.let {
                value = it
                return@produceState
            }
            if (artworkCache.isMissing(path)) {
                value = null
                return@produceState
            }
            val loaded = withContext(Dispatchers.IO) { loadArtwork(path, key.sizePx) }
            if (loaded != null) {
                artworkCache.put(key, loaded)
            } else {
                artworkCache.markMissing(path)
            }
            value = loaded
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            )
        }
    }
}

/** Reads the embedded artwork of [path], scaled down so no side exceeds [maxSizePx]. */
internal fun loadArtwork(path: Path, maxSizePx: Int = MAX_ARTWORK_PX): ImageBitmap? = runCatching {
    val bytes = AudioFileIO.read(path.toFile())
        .tag
        ?.firstArtwork
        ?.binaryData
        ?: return null
    SkiaImage.makeFromEncoded(bytes).use { image ->
        val scale = maxSizePx.toFloat() / maxOf(image.width, image.height)
        if (scale >= 1f) return image.toComposeImageBitmap()
        val width = (image.width * scale).roundToInt().coerceAtLeast(1)
        val height = (image.height * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap()
        bitmap.allocN32Pixels(width, height)
        Canvas(bitmap).use { canvas ->
            canvas.drawImageRect(
                image,
                Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                Rect.makeWH(width.toFloat(), height.toFloat()),
                FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
                null,
                true,
            )
        }
        bitmap.setImmutable()
        bitmap.asComposeImageBitmap()
    }
}.getOrNull()
