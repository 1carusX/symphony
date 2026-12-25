package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.desktop.library.DesktopTrack
import io.github.zyrouge.symphony.services.groove.SongFields
import io.github.zyrouge.symphony.ui.components.playlistCountValue
import io.github.zyrouge.symphony.ui.model.UiAlbum
import io.github.zyrouge.symphony.ui.model.UiAlbumArtist
import io.github.zyrouge.symphony.ui.model.UiArtist
import io.github.zyrouge.symphony.ui.model.UiGenre
import io.github.zyrouge.symphony.ui.model.UiMusicFolder
import io.github.zyrouge.symphony.ui.model.UiPlaylist
import io.github.zyrouge.symphony.ui.model.UiSong
import java.nio.file.Path

fun SongFields.toUiSong() = UiSong(
    id = id,
    title = title,
    album = album,
    artists = artists,
    albumArtists = albumArtists,
    genres = genres,
    durationMillis = duration,
    dateModifiedMillis = dateModified,
    trackNumber = trackNumber,
    discNumber = discNumber,
    path = path,
    coverKey = coverFile,
    encoder = encoder,
)

fun DesktopTrack.toUiSong() = fields.toUiSong().copy(path = path.toString())

/** 以保存顺序逐项匹配，重复路径保留，失联项留在原歌单中等待重扫。 */
internal fun UiPlaylist.availableSongs(songsById: Map<String, UiSong>): Sequence<UiSong> =
    trackIds.asSequence().mapNotNull(songsById::get)

internal data class DesktopPlaylistSummary(val countValue: String, val coverPath: Path?)

internal fun UiPlaylist.desktopSummary(songsById: Map<String, UiSong>): DesktopPlaylistSummary {
    // 卡片和推荐只需计数与首张封面，不必为每个歌单复制整份曲目列表。
    var count = 0
    var coverPath: Path? = null
    for (song in availableSongs(songsById)) {
        if (count == 0) coverPath = Path.of(song.path)
        count++
    }
    return DesktopPlaylistSummary(playlistCountValue(count, trackCount), coverPath)
}

fun List<UiSong>.toUiAlbums(): List<UiAlbum> = groupBy { it.album }
    .filterKeys { it.isNullOrBlank().not() }
    .map { (name, songs) ->
        UiAlbum(
            id = "album:${name.orEmpty()}",
            name = name.orEmpty(),
            artistNames = songs.flatMap { it.albumArtists.ifEmpty { it.artists } }.toSet(),
            startYear = null,
            endYear = null,
            trackCount = songs.size,
            durationMillis = songs.sumOf { it.durationMillis },
        )
    }
    .sortedBy { it.name.lowercase() }

fun List<UiSong>.toUiArtists(): List<UiArtist> = groupByArtist { it.artists }
    .map { (name, songs) ->
        UiArtist(
            name = name,
            albumCount = songs.mapNotNull { it.album }.toSet().size,
            trackCount = songs.size,
        )
    }
    .sortedBy { it.name.lowercase() }

fun List<UiSong>.toUiAlbumArtists(): List<UiAlbumArtist> = groupByArtist { it.albumArtists }
    .map { (name, songs) ->
        UiAlbumArtist(
            name = name,
            albumCount = songs.mapNotNull { it.album }.toSet().size,
            trackCount = songs.size,
        )
    }
    .sortedBy { it.name.lowercase() }

fun List<UiSong>.toUiGenres(): List<UiGenre> = groupByArtist { it.genres }
    .map { (name, songs) -> UiGenre(name = name, trackCount = songs.size) }
    .sortedBy { it.name.lowercase() }

fun List<UiSong>.toUiMusicFolders(): List<UiMusicFolder> = mapNotNull { song ->
    runCatching { Path.of(song.path).parent }.getOrNull()
}
    .distinct()
    .map { folder ->
        UiMusicFolder(
            id = "folder:$folder",
            name = folder.fileName?.toString() ?: folder.toString(),
            uri = null,
            path = folder.toString(),
        )
    }
    .sortedBy { it.path }

private fun List<UiSong>.groupByArtist(namesOf: (UiSong) -> Set<String>) =
    flatMap { song -> namesOf(song).map { it to song } }
        .groupBy({ it.first }, { it.second })
