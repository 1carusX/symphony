package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.desktop.writeFileAtomically
import io.github.zyrouge.symphony.ui.model.UiPlaylist
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** 歌单按曲目路径存储在 XDG 配置目录中，路径不变时重扫仍可关联。 */
class DesktopPlaylistStore(
    private val file: Path = defaultPlaylistFile(),
) {
    fun load(): List<UiPlaylist> = runCatching {
        if (!Files.isRegularFile(file)) return emptyList()
        val properties = Properties()
        Files.newInputStream(file).use(properties::load)
        properties.getProperty("playlist.ids")
            ?.split(',')
            ?.filter { it.isNotBlank() }
            .orEmpty()
            .mapNotNull { id ->
                val title = properties.getProperty("playlist.$id.title")
                    ?: return@mapNotNull null
                val trackIds = properties.getProperty("playlist.$id.paths")?.split('\u0000')
                    ?: properties.getProperty("playlist.$id.tracks")?.split('\n')
                UiPlaylist(
                    id = id,
                    title = title,
                    trackIds = trackIds.orEmpty().filter { it.isNotBlank() },
                    isLocal = false,
                )
            }
    }.getOrElse { emptyList() }

    fun save(playlists: List<UiPlaylist>): Boolean = writeFileAtomically(file) { stream ->
        val properties = Properties()
        properties.setProperty("playlist.ids", playlists.joinToString(",") { it.id })
        playlists.forEach { playlist ->
            val key = "playlist.${playlist.id}"
            properties.setProperty("$key.title", playlist.title)
            // 普通路径沿用旧版格式。文件名含换行时改用路径中不允许出现的 NUL。
            if (playlist.trackIds.any { '\n' in it }) {
                properties.setProperty("$key.paths", playlist.trackIds.joinToString("\u0000"))
            } else {
                properties.setProperty("$key.tracks", playlist.trackIds.joinToString("\n"))
            }
        }
        properties.store(stream, "Symphony desktop playlists")
    }

    companion object {
        fun defaultPlaylistFile(): Path {
            val configHome = System.getenv("XDG_CONFIG_HOME")
                ?.takeIf { it.isNotBlank() }
                ?: (System.getProperty("user.home") + "/.config")
            return Path.of(configHome, "symphony", "playlists.properties")
        }
    }
}
