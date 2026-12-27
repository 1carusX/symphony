package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.services.groove.buildM3u
import io.github.zyrouge.symphony.services.groove.parseM3u
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import kotlin.io.path.invariantSeparatorsPathString

internal data class ImportedPlaylist(
    val title: String,
    val trackIds: List<String>,
    val entryCount: Int,
)

internal class UnreadablePlaylistTrack(val file: Path) : IllegalArgumentException()

internal object DesktopM3u {
    private const val MAX_BYTES = 4 * 1024 * 1024
    private val reservedDevice = Regex("(?i)(con|prn|aux|nul|com[1-9¹²³]|lpt[1-9¹²³])")

    // 生成的文件名也能复制到 Windows。设备名即使带扩展名仍被系统保留。
    internal fun fileBase(title: String): String {
        val base = title.trim().map { if (it in "/\\:*?\"<>|" || it.isISOControl()) '_' else it }
            .joinToString("").trimStart('.').take(60).trimEnd { it == '.' || it.isWhitespace() || it.isHighSurrogate() }
            .ifBlank { "Symphony" }
        return if (reservedDevice.matches(base.substringBefore('.').trimEnd())) "_$base" else base
    }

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
        // macOS 的 /var 本身就是链接。若曲库也经链接打开，只展开最近的一层可保留原扫描前缀。
        val linkedParent by lazy {
            generateSequence(parent) { it.parent }.firstOrNull(Files::isSymbolicLink)?.let { link ->
                link.resolveSibling(Files.readSymbolicLink(link)).resolve(link.relativize(parent))
            }
        }
        // Windows 的 Path 按平台规则比较盘符和大小写，返回值保留扫描时的原始 ID。
        val byPath by lazy {
            if (File.separatorChar == '\\') libraryIds.associateBy { Path.of(it) } else emptyMap()
        }
        fun Path.libraryId(): String? {
            val path = normalize()
            return path.toString().takeIf { it in libraryIds } ?: byPath[path]
        }
        // 只读取歌单目录自身的链接信息，不访问歌单中任何候选文件。
        fun match(path: Path): String? {
            if (path.isAbsolute) return path.libraryId()
            return parent.resolve(path).libraryId() ?: realParent.resolve(path).libraryId()
                ?: linkedParent?.resolve(path)?.libraryId()
        }
        val tracks = entries.mapNotNull { entry ->
            try {
                when {
                    entry.startsWith("file:", ignoreCase = true) -> Path.of(URI.create(entry)).libraryId()
                    "://" in entry -> null
                    else -> {
                        // Unix 允许文件名包含反斜杠，原名无法匹配时再尝试 Windows 相对路径。
                        match(Path.of(entry)) ?: if ('\\' in entry) match(Path.of(entry.replace('\\', '/'))) else null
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
        val target = directory.toAbsolutePath()
        val realTarget = target.toRealPath()
        val parents = mutableMapOf<Path, Path>()
        require(trackIds.isNotEmpty())
        val paths = trackIds.map { id ->
            val path = Path.of(id)
            if (!path.isAbsolute || !Files.isRegularFile(path) || !Files.isReadable(path)) {
                throw UnreadablePlaylistTrack(path)
            }
            // 相对路径的两端都按实际目录计算，保留曲目文件名和用户选定的导出目录。
            val file = parents.getOrPut(path.parent) { path.parent.toRealPath() }.resolve(path.fileName)
            if (realTarget.root != file.root) return@map path.toUri().toASCIIString()
            val relative = realTarget.relativize(file).invariantSeparatorsPathString
            require('\r' !in relative && '\n' !in relative && relative.trimEnd() == relative)
            "./$relative"
        }
        val bytes = buildM3u(paths).encodeToByteArray()
        require(bytes.size <= MAX_BYTES)
        val base = fileBase(title)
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
