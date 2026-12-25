package io.github.zyrouge.symphony.ui.components

import androidx.compose.runtime.Composable
import io.github.zyrouge.symphony.ui.adapters.ResolvedPlaylist
import io.github.zyrouge.symphony.ui.helpers.ViewContext

@Composable
internal fun PlaylistInformationDialog(
    context: ViewContext,
    entry: ResolvedPlaylist,
    onDismissRequest: () -> Unit,
) {
    // 信息页展示的是歌单中实际保存的条目数，包含暂时失联的文件。
    val playlist = entry.playlist
    InformationDialog(
        context,
        header = {
            InformationHeader(
                image = entry.artwork,
                title = { LongPressCopyableText(context, entry.title) },
                subtitle = context.symphony.t.XSongs(playlist.numberOfTracks.toString()),
            )
        },
        content = {
            InformationKeyValue(context.symphony.t.TrackCount) {
                LongPressCopyableText(context, playlist.numberOfTracks.toString())
            }
            InformationKeyValue(context.symphony.t.PlaylistStoreLocation) {
                LongPressCopyableText(
                    context,
                    when {
                        playlist.isLocal -> context.symphony.t.LocalStorage
                        else -> context.symphony.t.AppBuiltIn
                    }
                )
            }
            playlist.path?.let {
                InformationKeyValue(context.symphony.t.Path, mono = true) {
                    LongPressCopyableText(context, it)
                }
            }
            InformationKeyValue(context.symphony.t.Id, mono = true) {
                LongPressCopyableText(context, playlist.id)
            }
        },
        onDismissRequest = onDismissRequest,
    )
}
