package io.github.zyrouge.symphony.ui.adapters

import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.services.groove.Playlist
import io.github.zyrouge.symphony.ui.components.playlistCountValue
import io.github.zyrouge.symphony.ui.helpers.Assets

/** 每次曲库或歌单变化时解析一次。按保存顺序保留重复项，排序只影响展示和播放。 */
internal class ResolvedPlaylist(val playlist: Playlist, private val symphony: Symphony) {
    // 曲库缓存可跨语言切换复用，展示时读取当前翻译。
    val title get() = playlist.displayTitle(symphony.t)
    val songIds = playlist.getSongIds(symphony)
    val countValue = playlistCountValue(songIds.size, playlist.numberOfTracks)
    val unavailableCount = playlist.numberOfTracks - songIds.size

    val artwork by lazy {
        val request = songIds.firstOrNull()?.let { symphony.groove.song.createArtworkImageRequest(it) }
            ?: Assets.createPlaceholderImageRequest(symphony)
        request.build()
    }
}
