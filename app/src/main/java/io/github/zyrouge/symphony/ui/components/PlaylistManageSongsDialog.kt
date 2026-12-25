package io.github.zyrouge.symphony.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import io.github.zyrouge.symphony.ui.adapters.ResolvedPlaylist
import io.github.zyrouge.symphony.ui.adapters.toUiSong
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.utils.DurationUtils

@Composable
internal fun PlaylistManageSongsDialog(
    context: ViewContext,
    entry: ResolvedPlaylist,
    onDismiss: () -> Unit,
    onDone: (List<String>) -> Unit,
) {
    val library = context.symphony.groove.song
    val ids by library.all.collectAsState()
    BentoManageSongsDialog(
        strings = context.symphony.t,
        selectedSongIds = entry.songIds,
        unavailableCount = entry.unavailableCount,
        songs = remember(library, ids) { ids.mapNotNull { library.get(it)?.toUiSong() } },
        formatDuration = { DurationUtils.formatMs(it) },
        artwork = { song, modifier ->
            library.get(song.id)?.let {
                AsyncImage(
                    it.createArtworkImageRequest(context.symphony).build(),
                    null,
                    contentScale = ContentScale.Crop,
                    modifier = modifier,
                )
            }
        },
        onDismiss = onDismiss,
        onDone = onDone,
    )
}
