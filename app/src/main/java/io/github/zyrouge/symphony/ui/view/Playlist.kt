package io.github.zyrouge.symphony.ui.view

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.zyrouge.symphony.ui.adapters.ResolvedPlaylist
import io.github.zyrouge.symphony.ui.components.BentoMoreButton
import io.github.zyrouge.symphony.ui.components.PlaylistDropdownMenu
import io.github.zyrouge.symphony.ui.components.PlaylistManageSongsDialog
import io.github.zyrouge.symphony.ui.helpers.LocalGrooveVersion
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.ui.view.detail.DetailAlbumsTile
import io.github.zyrouge.symphony.ui.view.detail.DetailIconCoverTile
import io.github.zyrouge.symphony.ui.view.detail.DetailMosaicCoverTile
import io.github.zyrouge.symphony.ui.view.detail.detailAlbumsOf
import io.github.zyrouge.symphony.ui.view.detail.detailAlbumsRowSpan
import kotlinx.serialization.Serializable

@Serializable
data class PlaylistViewRoute(val playlistId: String)

/**
 * The playlist detail page: a mosaic cover (an icon for Favorites and empty
 * playlists), the songs in the playlist's own sort order, an Edit songs tile
 * and "Remove from playlist" rows for playlists stored in the app, and the
 * albums in the playlist as a side tile.
 */
@Composable
fun PlaylistView(context: ViewContext, route: PlaylistViewRoute) {
    var updateCounter by remember { mutableIntStateOf(0) }
    val playlists by context.symphony.groove.playlist.all.collectAsState()
    val grooveVersion = LocalGrooveVersion.current
    val entry = remember(route.playlistId, playlists, updateCounter, grooveVersion) {
        context.symphony.groove.playlist.get(route.playlistId)?.let { ResolvedPlaylist(it, context.symphony) }
    }
    var showOptionsMenu by remember { mutableStateOf(false) }
    var showSongsPicker by remember { mutableStateOf(false) }

    fun incrementUpdateCounter() {
        updateCounter = if (updateCounter > 25) 0 else updateCounter + 1
    }

    if (entry == null) {
        BentoCollectionUnknownPage(
            label = context.symphony.t.Playlist,
            message = context.symphony.t.UnknownPlaylistX(route.playlistId),
            icon = Icons.AutoMirrored.Filled.QueueMusic,
            onBack = { context.navController.popBackStack() },
        )
        return
    }
    val value = entry.playlist
    val songIds = entry.songIds
    val albums = remember(entry) { detailAlbumsOf(context, songIds) }
    val isFavoritesPlaylist = context.symphony.groove.playlist.isFavoritesPlaylist(value)
    // 每次重扫都会重新读取文件型歌单，因此只编辑应用内歌单。
    val isEditable = value.isNotLocal

    BentoCollectionPage(
        context = context,
        label = context.symphony.t.Playlist,
        title = entry.title,
        songIds = songIds,
        savedSongCount = value.numberOfTracks,
        onBack = { context.navController.popBackStack() },
        sortByEntry = context.symphony.settings.lastUsedPlaylistSongsSortBy,
        sortReverseEntry = context.symphony.settings.lastUsedPlaylistSongsSortReverse,
        emptyMessage = context.symphony.t.DamnThisIsSoEmpty,
        cover = { geometry ->
            when {
                isFavoritesPlaylist -> DetailIconCoverTile(Icons.Filled.Favorite, geometry)
                songIds.isEmpty() -> DetailIconCoverTile(Icons.AutoMirrored.Filled.QueueMusic, geometry)
                else -> DetailMosaicCoverTile(context, songIds, geometry)
            }
        },
        trailingMenu = {
            Box {
                BentoMoreButton(context.symphony.t.More, onClick = { showOptionsMenu = true })
                PlaylistDropdownMenu(
                    context,
                    entry,
                    expanded = showOptionsMenu,
                    onSongsChanged = { incrementUpdateCounter() },
                    onRename = { incrementUpdateCounter() },
                    onDelete = { context.navController.popBackStack() },
                    onDismissRequest = { showOptionsMenu = false },
                )
            }
        },
        sideTiles = when {
            albums.isEmpty() -> emptyList()
            else -> listOf(
                DetailSideTile(
                    id = "albums",
                    rowSpan = { detailAlbumsRowSpan(it, albums.size) },
                ) { geometry ->
                    DetailAlbumsTile(context, context.symphony.t.Albums, albums, geometry)
                },
            )
        },
        onEditSongs = when {
            isEditable -> {
                { showSongsPicker = true }
            }

            else -> null
        },
        onRemoveFromPlaylist = if (isEditable && !isFavoritesPlaylist) {
            { displayedIds, index, reversed ->
                context.symphony.groove.playlist.removeSong(value, displayedIds, index, reversed)
                incrementUpdateCounter()
            }
        } else {
            null
        },
    )

    if (showSongsPicker) {
        PlaylistManageSongsDialog(
            context,
            entry = entry,
            onDismiss = { showSongsPicker = false },
            onDone = {
                context.symphony.groove.playlist.update(value, it)
                incrementUpdateCounter()
                showSongsPicker = false
            },
        )
    }
}
