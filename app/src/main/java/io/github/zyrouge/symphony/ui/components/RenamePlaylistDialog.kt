package io.github.zyrouge.symphony.ui.components

import androidx.compose.runtime.Composable
import io.github.zyrouge.symphony.services.groove.Playlist
import io.github.zyrouge.symphony.ui.adapters.displayTitle
import io.github.zyrouge.symphony.ui.helpers.ViewContext

@Composable
fun RenamePlaylistDialog(
    context: ViewContext,
    playlist: Playlist,
    onRename: () -> Unit = {},
    onDismissRequest: () -> Unit,
) {
    BentoPlaylistNameDialog(
        strings = context.symphony.t,
        dialogTitle = context.symphony.t.RenamePlaylist,
        initialTitle = playlist.displayTitle(context.symphony.t),
        rename = true,
        onConfirm = { title ->
            onRename()
            onDismissRequest()
            context.symphony.groove.playlist.renamePlaylist(playlist, title)
        },
        onDismissRequest = onDismissRequest,
    )
}
