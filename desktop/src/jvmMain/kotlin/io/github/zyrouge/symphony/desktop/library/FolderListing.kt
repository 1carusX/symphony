package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.desktop.DesktopPlatform
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

internal data class FolderListing(
    val directory: Path?,
    val children: List<Path>,
    val playlists: List<Path> = emptyList(),
    val otherDrives: List<Path> = emptyList(),
)

internal fun listFolders(input: String, includePlaylists: Boolean = false): FolderListing? = runCatching {
    val path = Path.of(input).normalize()
    if (!path.isAbsolute) return null
    val children = mutableListOf<Path>()
    val playlists = mutableListOf<Path>()
    Files.newDirectoryStream(path).use { entries ->
        for (entry in entries) {
            if (entry.fileName.toString().startsWith(".")) continue
            when {
                Files.isDirectory(entry) -> children.add(entry)
                includePlaylists && DesktopM3u.supports(entry) && Files.isRegularFile(entry) -> playlists.add(entry)
            }
        }
    }
    val byName = compareBy<Path> { it.fileName.toString().lowercase() }
    val drives = if (DesktopPlatform.current == DesktopPlatform.WINDOWS) {
        FileSystems.getDefault().rootDirectories.filter { it != path.root }
    } else {
        emptyList()
    }
    FolderListing(path, children.sortedWith(byName), playlists.sortedWith(byName), drives)
}.getOrNull()
