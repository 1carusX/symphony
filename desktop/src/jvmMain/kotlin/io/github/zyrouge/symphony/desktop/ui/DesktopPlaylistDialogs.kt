package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.desktop.library.DesktopM3u
import io.github.zyrouge.symphony.desktop.library.ImportedPlaylist
import io.github.zyrouge.symphony.desktop.library.UnreadablePlaylistTrack
import io.github.zyrouge.symphony.desktop.ui.adapters.DesktopUiLibraryController
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.components.BentoConfirmationDialog
import io.github.zyrouge.symphony.ui.components.BentoDeletePlaylistMenuItem
import io.github.zyrouge.symphony.ui.components.BentoManageSongsDialog
import io.github.zyrouge.symphony.ui.components.BentoMenu
import io.github.zyrouge.symphony.ui.components.BentoMoreButton
import io.github.zyrouge.symphony.ui.components.BentoPlaylistEditMenuItems
import io.github.zyrouge.symphony.ui.components.BentoPlaylistNameDialog
import io.github.zyrouge.symphony.ui.components.BentoSheetButton
import io.github.zyrouge.symphony.ui.components.BentoSheetDialog
import io.github.zyrouge.symphony.ui.model.UiPlaylist
import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors
import io.github.zyrouge.symphony.utils.DurationUtils
import java.io.IOException
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal sealed interface PlaylistAction {
    data class Create(val ids: List<String>, val imported: ImportedPlaylist? = null) : PlaylistAction
    data class Manage(val playlist: UiPlaylist) : PlaylistAction
    data class Rename(val playlist: UiPlaylist) : PlaylistAction
    data class Delete(val playlist: UiPlaylist) : PlaylistAction
    data object Import : PlaylistAction
    data class Read(val file: Path) : PlaylistAction
    data class Export(val playlist: UiPlaylist) : PlaylistAction
    data class Write(val playlist: UiPlaylist, val directory: Path) : PlaylistAction
    data class Result(val title: String, val detail: String) : PlaylistAction
}

@Composable
internal fun DesktopPlaylistMenu(
    strings: Strings,
    playlist: UiPlaylist,
    onAction: (PlaylistAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        BentoMoreButton(strings.More, onClick = { expanded = true })
        BentoMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BentoPlaylistEditMenuItems(
                strings = strings,
                onManageSongs = { onAction(PlaylistAction.Manage(playlist)) },
                onRename = { onAction(PlaylistAction.Rename(playlist)) },
                onExport = { onAction(PlaylistAction.Export(playlist)) },
                onDismiss = { expanded = false },
            )
            BentoDeletePlaylistMenuItem(strings) {
                expanded = false
                onAction(PlaylistAction.Delete(playlist))
            }
        }
    }
}

@Composable
internal fun DesktopPlaylistDialogs(
    action: PlaylistAction,
    strings: Strings,
    library: DesktopUiLibraryController,
    root: Path?,
    songs: Map<String, UiSong>,
    onChange: (PlaylistAction?) -> Unit,
    onDeleted: () -> Unit,
) {
    fun dismiss() = onChange(null)

    var failed by remember(action) { mutableStateOf(false) }
    val errorMessage = if (failed) strings.PlaylistSaveFailed else null
    fun complete(saved: Boolean) {
        failed = !saved
        if (saved) dismiss()
    }

    when (action) {
        is PlaylistAction.Create -> {
            val imported = action.imported
            val count = action.ids.size
            val matched = if (imported != null && count != imported.entryCount) {
                "$count / ${imported.entryCount}"
            } else {
                count.toString()
            }
            BentoPlaylistNameDialog(
                strings = strings,
                dialogTitle = if (imported == null) strings.NewPlaylist else strings.ImportPlaylist,
                initialTitle = imported?.title.orEmpty(),
                subtitle = if (count == 0) null else strings.XSongs(matched),
                errorMessage = errorMessage,
                onConfirm = { title -> complete(library.createPlaylist(title, action.ids)) },
                onDismissRequest = ::dismiss,
            )
        }
        is PlaylistAction.Manage -> BentoManageSongsDialog(
            strings = strings,
            selectedSongIds = action.playlist.trackIds,
            songs = songs.values,
            formatDuration = DurationUtils::formatMs,
            artwork = { song, modifier -> DesktopArtwork(Path.of(song.path), modifier) },
            onDismiss = ::dismiss,
            errorMessage = errorMessage,
            onDone = { ids -> complete(library.updatePlaylistSongs(action.playlist.id, ids)) },
        )
        is PlaylistAction.Rename -> BentoPlaylistNameDialog(
            strings = strings,
            dialogTitle = strings.RenamePlaylist,
            initialTitle = action.playlist.title,
            rename = true,
            errorMessage = errorMessage,
            onConfirm = { name -> complete(library.renamePlaylist(action.playlist.id, name)) },
            onDismissRequest = ::dismiss,
        )
        is PlaylistAction.Delete -> BentoConfirmationDialog(
            title = { Text(strings.DeletePlaylist) },
            description = { Text(strings.DeletePlaylistNoteX(action.playlist.title)) },
            confirmLabel = strings.Delete,
            cancelLabel = strings.Cancel,
            errorMessage = errorMessage,
            onResult = { confirmed ->
                if (!confirmed) {
                    dismiss()
                } else {
                    val deleted = library.deletePlaylist(action.playlist.id)
                    if (deleted) onDeleted()
                    complete(deleted)
                }
            },
        )
        PlaylistAction.Import -> DesktopFolderDialog(
            strings = strings,
            title = strings.ImportPlaylist,
            initial = root,
            pickPlaylist = true,
            onOpen = { onChange(PlaylistAction.Read(it)) },
            onDismiss = ::dismiss,
        )
        is PlaylistAction.Export -> DesktopFolderDialog(
            strings = strings,
            title = strings.Export,
            initial = root,
            confirmLabel = strings.Export,
            onOpen = { onChange(PlaylistAction.Write(action.playlist, it)) },
            onDismiss = ::dismiss,
        )
        is PlaylistAction.Read -> LaunchedEffect(action) {
            val imported = withContext(Dispatchers.IO) {
                runCatching { DesktopM3u.read(action.file, songs.keys) }.getOrNull()
            }
            onChange(
                if (imported == null) {
                    PlaylistAction.Result(strings.InvalidM3UFile, action.file.fileName.toString())
                } else {
                    PlaylistAction.Create(imported.trackIds, imported)
                },
            )
        }
        is PlaylistAction.Write -> LaunchedEffect(action) {
            val playlist = action.playlist
            val result = try {
                val output = withContext(Dispatchers.IO) {
                    DesktopM3u.write(action.directory, playlist.title, playlist.trackIds)
                }
                PlaylistAction.Result(strings.ExportedX(playlist.title), output.toString())
            } catch (error: UnreadablePlaylistTrack) {
                PlaylistAction.Result(strings.ExportFailedX(strings.FileIsNotReadable), error.file.toString())
            } catch (_: IllegalArgumentException) {
                PlaylistAction.Result(strings.ExportFailedX(strings.InvalidM3UFile), playlist.title)
            } catch (error: IOException) {
                val reason = error.localizedMessage ?: strings.UnknownSymbol
                PlaylistAction.Result(strings.ExportFailedX(reason), action.directory.toString())
            }
            onChange(result)
        }
        is PlaylistAction.Result -> BentoSheetDialog(
            title = action.title,
            onDismissRequest = ::dismiss,
            actions = { BentoSheetButton(strings.Done, ::dismiss, primary = true) },
        ) {
            Text(
                action.detail,
                color = LocalBentoColors.current.sub,
                style = BentoTypography.body,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}
