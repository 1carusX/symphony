package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.desktop.library.DesktopTrack
import io.github.zyrouge.symphony.desktop.library.readDesktopLyrics
import io.github.zyrouge.symphony.ui.contracts.UiLibraryController
import io.github.zyrouge.symphony.ui.model.UiArtwork
import io.github.zyrouge.symphony.ui.model.UiLyrics
import io.github.zyrouge.symphony.ui.model.UiPlaylist
import io.github.zyrouge.symphony.ui.model.UiSong
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

class DesktopUiLibraryController(
    scope: CoroutineScope,
    initialPlaylists: List<UiPlaylist> = emptyList(),
    private val onPlaylistsChanged: (List<UiPlaylist>) -> Boolean = { true },
    initialFavorites: Set<String> = emptySet(),
) : UiLibraryController {
    private val _isScanning = MutableStateFlow(false)
    override val isScanning = _isScanning.asStateFlow()

    private val _songs = MutableStateFlow<List<UiSong>>(emptyList())
    override val songs = _songs.asStateFlow()

    override val albums = songs
        .map { it.toUiAlbums() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val artists = songs
        .map { it.toUiArtists() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val albumArtists = songs
        .map { it.toUiAlbumArtists() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val genres = songs
        .map { it.toUiGenres() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _playlists = MutableStateFlow(initialPlaylists)
    override val playlists = _playlists.asStateFlow()
    private var playlistIds = 0
    override val musicFolders = songs
        .map { it.toUiMusicFolders() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _favorites = MutableStateFlow(initialFavorites)
    override val favorites = _favorites.asStateFlow()

    fun toggleFavorite(id: String) {
        val current = _favorites.value
        _favorites.value = if (id in current) current - id else current + id
    }

    fun beginScan() {
        _isScanning.value = true
    }

    private var embeddedLyrics = emptyMap<String, String>()

    suspend fun lyrics(song: UiSong): UiLyrics? {
        val embedded = embeddedLyrics[song.id]
        return withContext(Dispatchers.IO) {
            readDesktopLyrics(Path.of(song.path), embedded)?.let { UiLyrics(it.pairs, it.isSynced) }
        }
    }

    fun updateTracks(tracks: List<DesktopTrack>) {
        embeddedLyrics = buildMap {
            tracks.forEach { track ->
                track.embeddedLyrics?.let { put(track.fields.id, it) }
            }
        }
        _songs.value = tracks.map { it.toUiSong() }
        _isScanning.value = false
    }

    fun endScan() {
        _isScanning.value = false
    }

    @Synchronized
    override fun createPlaylist(title: String, songIds: List<String>): Boolean {
        val usedIds = _playlists.value.mapTo(mutableSetOf()) { it.id }
        while ("local-$playlistIds" in usedIds) playlistIds++
        val playlist = UiPlaylist(
            id = "local-$playlistIds",
            title = title,
            trackIds = songIds.toList(),
            isLocal = false,
        )
        if (!updatePlaylists(_playlists.value + playlist)) return false
        playlistIds++
        return true
    }

    fun renamePlaylist(id: String, title: String): Boolean = editPlaylist(id) { it.copy(title = title) }

    override fun deletePlaylist(playlistId: String): Boolean = editPlaylist(playlistId) { null }

    override fun updatePlaylistSongs(playlistId: String, songIds: List<String>): Boolean =
        editPlaylist(playlistId) { it.copy(trackIds = songIds.toList()) }

    @Synchronized
    private fun editPlaylist(id: String, edit: (UiPlaylist) -> UiPlaylist?): Boolean {
        val current = _playlists.value
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return false
        val updated = current.toMutableList()
        val replacement = edit(current[index])
        if (replacement == null) updated.removeAt(index) else updated[index] = replacement
        return updatePlaylists(updated)
    }

    private fun updatePlaylists(playlists: List<UiPlaylist>): Boolean {
        // 先写入完整候选列表，失败时界面仍可基于原歌单重试。
        if (!onPlaylistsChanged(playlists)) return false
        _playlists.value = playlists
        return true
    }

    override fun songArtwork(songId: String) = UiArtwork.Song(songId)
    override fun albumArtwork(albumId: String) = UiArtwork.Album(albumId)
    override fun artistArtwork(name: String) = UiArtwork.Artist(name)
    override fun albumArtistArtwork(name: String) = UiArtwork.AlbumArtist(name)
    override fun playlistArtwork(playlistId: String) = UiArtwork.Playlist(playlistId)
    override fun genreArtwork(name: String) = UiArtwork.Genre(name)
}
