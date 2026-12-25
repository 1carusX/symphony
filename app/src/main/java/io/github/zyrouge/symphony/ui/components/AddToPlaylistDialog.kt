package io.github.zyrouge.symphony.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.zyrouge.symphony.ui.adapters.ResolvedPlaylist
import io.github.zyrouge.symphony.ui.helpers.LocalGrooveVersion
import io.github.zyrouge.symphony.ui.helpers.ViewContext

/**
 * Adds [songIds] to playlists: a "New playlist" row, then one checkbox per
 * in-app playlist, ticked when it already holds every song. The ticks are
 * applied on Done; a playlist never gets a song twice.
 */
@Composable
fun AddToPlaylistDialog(
    context: ViewContext,
    songIds: List<String>,
    onDismissRequest: () -> Unit,
) {
    val playlistRepository = context.symphony.groove.playlist
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    val allPlaylistsIds by playlistRepository.all.collectAsState()
    val playlistsUpdateId by playlistRepository.updateId.collectAsState()
    val addedSongIds = remember(songIds) { songIds.distinct() }
    val playlists = remember(allPlaylistsIds, playlistsUpdateId, LocalGrooveVersion.current) {
        allPlaylistsIds
            .mapNotNull { id ->
                playlistRepository.get(id)?.takeIf { it.isNotLocal }
                    ?.let { ResolvedPlaylist(it, context.symphony) }
            }
    }
    // 仅判断勾选时按 ID 去重，展示和提交仍保留原歌单中的重复项。
    val holdsAll = remember(playlists, addedSongIds) {
        playlists.associate { entry ->
            entry.playlist.id to (addedSongIds.isNotEmpty() && entry.songIds.toHashSet().containsAll(addedSongIds))
        }
    }
    // The ticks the user changed, by playlist id.
    val picked = remember { mutableStateMapOf<String, Boolean>() }

    fun applyPicked() {
        playlists.forEach { entry ->
            val playlist = entry.playlist
            val add = picked[playlist.id] ?: return@forEach
            if (add == holdsAll[playlist.id]) return@forEach
            playlistRepository.update(
                playlist,
                togglePlaylistSongs(entry.songIds, addedSongIds, add),
            )
        }
    }

    if (!showNewPlaylistDialog) {
        val songs = addedSongIds.mapNotNull { context.symphony.groove.song.get(it) }
        BentoSheetDialog(
            title = context.symphony.t.AddToPlaylist,
            subtitle = when {
                songs.size == 1 -> listOf(songs[0].title)
                    .plus(songs[0].artists)
                    .joinToString(" · ")

                else -> context.symphony.t.XSongs(addedSongIds.size.toString())
            },
            onDismissRequest = onDismissRequest,
            actions = {
                BentoSheetButton(
                    label = context.symphony.t.Done,
                    primary = true,
                    onClick = {
                        applyPicked()
                        onDismissRequest()
                    },
                )
            },
        ) {
            BentoSheetActionRow(
                title = context.symphony.t.NewPlaylist,
                leading = { BentoSheetIconWell(Icons.Rounded.Add) },
                onClick = { showNewPlaylistDialog = true },
            )
            playlists.forEach { entry ->
                val playlist = entry.playlist
                BentoSheetCheckRow(
                    title = entry.title,
                    subtitle = context.symphony.t.XSongs(entry.countValue),
                    checked = picked[playlist.id] ?: holdsAll[playlist.id] ?: false,
                    onCheckedChange = { picked[playlist.id] = it },
                    leading = { BentoSheetArt(entry.artwork) },
                )
            }
        }
    }

    if (showNewPlaylistDialog) {
        NewPlaylistDialog(
            context = context,
            initialSongIds = addedSongIds,
            onDone = { playlist ->
                showNewPlaylistDialog = false
                playlistRepository.add(playlist)
            },
            onDismissRequest = {
                showNewPlaylistDialog = false
            }
        )
    }
}

/**
 * [current] with [songIds] appended (skipping songs it already holds) when
 * [add] is true, or with every occurrence of them removed otherwise.
 */
internal fun togglePlaylistSongs(
    current: List<String>,
    songIds: List<String>,
    add: Boolean,
): List<String> = when {
    add -> {
        val held = current.toHashSet()
        current + songIds.filter { held.add(it) }
    }

    else -> {
        val removed = songIds.toHashSet()
        current.filter { it !in removed }
    }
}
