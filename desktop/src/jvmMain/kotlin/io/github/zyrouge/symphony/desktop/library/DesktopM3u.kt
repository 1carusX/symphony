package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.services.groove.buildM3u
import io.github.zyrouge.symphony.services.groove.parseM3u
import java.io.IOException
import java.net.URI
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW

internal data class ImportedPlaylist(
    val title: String,
    val trackIds: List<String>,
    val entryCount: Int,
)

internal class UnreadablePlaylistTrack(val file: Path) : IllegalArgumentException()

internal object DesktopM3u {
    private const val MAX_BYTES = 4 * 1024 * 1024

    fun supports(path: Path) = path.fileName?.toString()?.substringAfterLast('.')?.lowercase() in
        setOf("m3u", "m3u8")

    /** 只匹配已扫描的本地曲目。歌单里的路径不能触发网络访问或读取曲库以外的文件。 */
    fun read(source: Path, libraryIds: Set<String>): ImportedPlaylist? {
        if (!supports(source) || !Files.isRegularFile(source)) return null
        val bytes = Files.newInputStream(source).use { it.readNBytes(MAX_BYTES + 1) }
        if (bytes.size > MAX_BYTES) return null
        val text = bytes.decodeToString(throwOnInvalidSequence = true)
        val entries = parseM3u(text)
        val parent = source.toAbsolutePath().parent
        val realParent by lazy { parent.toRealPath() }
        fun Path.libraryId() = normalize().toString().takeIf { it in libraryIds }
        val tracks = entries.mapNotNull { entry ->
            try {
                when {
                    entry.startsWith("file:", ignoreCase = true) -> Path.of(URI.create(entry)).libraryId()
                    "://" in entry -> null
                    else -> {
                        // 链接可能位于扫描根目录的中间层。先保留原路径，再匹配实际目录。
                        // 只解析歌单所在目录，不访问歌单条目指向的文件。
                        val path = Path.of(entry)
                        if (path.isAbsolute) {
                            path.libraryId()
                        } else {
                            parent.resolve(path).libraryId() ?: realParent.resolve(path).libraryId()
                        }
                    }
                }
            } catch (_: IllegalArgumentException) {
                null
            }
        }
        if (tracks.isEmpty()) return null
        return ImportedPlaylist(source.fileName.toString().substringBeforeLast('.'), tracks, entries.size)
    }

    /** 桌面歌曲 ID 即绝对路径。无法完整表示的歌单不写入磁盘。 */
    fun write(directory: Path, title: String, trackIds: List<String>): Path {
        val target = directory.toRealPath()
        require(trackIds.isNotEmpty())
        val paths = trackIds.map { id ->
            val path = Path.of(id)
            if (!path.isAbsolute || !Files.isRegularFile(path) || !Files.isReadable(path)) {
                throw UnreadablePlaylistTrack(path)
            }
            val relative = target.relativize(path).toString()
            require('\r' !in relative && '\n' !in relative && relative.trimEnd() == relative)
            "./$relative"
        }
        val bytes = buildM3u(paths).encodeToByteArray()
        require(bytes.size <= MAX_BYTES)
        val base = title.trim().map { if (it in "/\\" || it.isISOControl()) '_' else it }
            .joinToString("").trimStart('.').take(60).ifBlank { "Symphony" }
        for (copy in 1..1000) {
            val suffix = if (copy == 1) "" else " ($copy)"
            val destination = target.resolve("$base$suffix.m3u8")
            val output = try {
                Files.newOutputStream(destination, CREATE_NEW)
            } catch (_: FileAlreadyExistsException) {
                continue
            }
            try {
                output.use { it.write(bytes) }
            } catch (error: IOException) {
                Files.deleteIfExists(destination)
                throw error
            }
            return destination
        }
        throw FileAlreadyExistsException(base)
    }
}
