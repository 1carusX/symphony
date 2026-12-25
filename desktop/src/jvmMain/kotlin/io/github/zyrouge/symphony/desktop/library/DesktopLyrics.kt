package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.utils.TimedContent
import java.nio.file.Files
import java.nio.file.Path

private const val MAX_LRC_BYTES = 2 * 1024 * 1024

/** 外置歌词优先，缺失、不可读或过大的歌词文件回退到内嵌文本。 */
internal fun readDesktopLyrics(track: Path, embedded: String?): TimedContent? {
    val sidecar = track.resolveSibling(track.fileName.toString().substringBeforeLast('.') + ".lrc")
    val external = runCatching {
        if (!Files.isRegularFile(sidecar)) return@runCatching null
        Files.newInputStream(sidecar).use { input ->
            input.readNBytes(MAX_LRC_BYTES + 1)
                .takeIf { it.size <= MAX_LRC_BYTES }
                ?.decodeToString(throwOnInvalidSequence = true)
        }
    }.getOrNull()
    return sequenceOf(external, embedded)
        .filterNotNull()
        .filter { it.isNotBlank() }
        .map { TimedContent.fromLyrics(it) }
        .firstOrNull { text -> text.pairs.any { it.second.isNotBlank() } }
}
