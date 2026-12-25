package io.github.zyrouge.symphony.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.zyrouge.symphony.services.groove.MediaExposer
import io.github.zyrouge.symphony.ui.adapters.ResolvedPlaylist
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.utils.Logger

@Composable
internal fun PlaylistDropdownMenu(
    context: ViewContext,
    entry: ResolvedPlaylist,
    expanded: Boolean,
    onSongsChanged: (() -> Unit) = {},
    onRename: (() -> Unit) = {},
    onDelete: (() -> Unit) = {},
    onDismissRequest: () -> Unit,
) {
    val playlist = entry.playlist
    val savePlaylistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(MediaExposer.MIMETYPE_M3U)
    ) { uri ->
        uri?.let { _ ->
            try {
                context.symphony.groove.playlist.savePlaylistToUri(playlist, uri)
                Toast.makeText(
                    context.activity,
                    context.symphony.t.ExportedX(entry.title),
                    Toast.LENGTH_SHORT,
                ).show()
            } catch (err: Exception) {
                Logger.error("PlaylistTile", "export failed (activity result)", err)
                Toast.makeText(
                    context.activity,
                    context.symphony.t.ExportFailedX(
                        err.localizedMessage ?: err.toString()
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    var showSongsPicker by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    BentoMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        header = {
            BentoMenuHeader(
                title = entry.title,
                subtitle = context.symphony.t.Playlist + " · " +
                    context.symphony.t.XSongs(entry.countValue),
                art = { BentoMenuArt(entry.artwork) },
            )
        },
    ) {
        // 空列表不能替换当前播放队列。管理、重命名等操作仍然可用。
        if (entry.songIds.isNotEmpty()) {
            BentoQueueMenuItems(
                context = context,
                orderedSongIds = {
                    context.symphony.groove.song.sort(
                        entry.songIds,
                        context.symphony.settings.lastUsedPlaylistSongsSortBy.value,
                        context.symphony.settings.lastUsedPlaylistSongsSortReverse.value,
                    )
                },
                queueSongIds = { entry.songIds },
                source = entry.title,
                onDismissRequest = onDismissRequest,
                onAddToPlaylist = { showAddToPlaylistDialog = true },
            )
            BentoMenuDivider()
        }
        if (playlist.isNotLocal) {
            BentoPlaylistEditMenuItems(
                strings = context.symphony.t,
                onDismiss = onDismissRequest,
                onManageSongs = { showSongsPicker = true },
                onRename = { showRenameDialog = true },
                onExport = {
                    try {
                        savePlaylistLauncher.launch("${entry.title}.m3u")
                    } catch (err: Exception) {
                        Logger.error("PlaylistTile", "export failed", err)
                        Toast.makeText(
                            context.activity,
                            context.symphony.t.ExportFailedX(
                                err.localizedMessage ?: err.toString()
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
        }
        BentoMenuItem(
            label = context.symphony.t.Details,
            icon = Icons.Outlined.Info,
            onClick = {
                onDismissRequest()
                showInfoDialog = true
            }
        )
        if (!context.symphony.groove.playlist.isBuiltInPlaylist(playlist)) {
            BentoDeletePlaylistMenuItem(context.symphony.t) {
                onDismissRequest()
                showDeleteDialog = true
            }
        }
    }

    if (showInfoDialog) {
        PlaylistInformationDialog(
            context,
            entry = entry,
            onDismissRequest = {
                showInfoDialog = false
            }
        )
    }

    if (showSongsPicker) {
        PlaylistManageSongsDialog(
            context,
            entry = entry,
            onDismiss = { showSongsPicker = false },
            onDone = {
                context.symphony.groove.playlist.update(playlist, it)
                onSongsChanged()
                showSongsPicker = false
            }
        )
    }

    if (showDeleteDialog) {
        ConfirmationDialog(
            context,
            title = {
                Text(context.symphony.t.DeletePlaylist)
            },
            description = {
                Text(context.symphony.t.DeletePlaylistNoteX(entry.title))
            },
            confirmLabel = context.symphony.t.Delete,
            cancelLabel = context.symphony.t.Cancel,
            onResult = { result ->
                showDeleteDialog = false
                if (result) {
                    onDelete()
                    context.symphony.groove.playlist.delete(playlist.id)
                }
            }
        )
    }

    if (showAddToPlaylistDialog) {
        AddToPlaylistDialog(
            context,
            songIds = entry.songIds,
            onDismissRequest = {
                showAddToPlaylistDialog = false
            }
        )
    }

    if (showRenameDialog) {
        RenamePlaylistDialog(
            context,
            playlist = playlist,
            onRename = onRename,
            onDismissRequest = {
                showRenameDialog = false
            }
        )
    }
}
