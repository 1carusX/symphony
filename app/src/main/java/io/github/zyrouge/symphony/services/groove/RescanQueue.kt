package io.github.zyrouge.symphony.services.groove

import io.github.zyrouge.symphony.services.radio.RadioQueue

/** 文档身份只在本次重扫期间有效，不写入持久化队列。 */
internal data class RescanDocument(val uri: String, val path: String)

internal data class RescanTrack(val id: String, val document: RescanDocument, val duration: Long)

internal class RescanQueue(
    private val previous: RadioQueue.Serialized,
    documentOf: (String) -> RescanDocument?,
) {
    private val documents = previous.currentQueue.distinct().associateWith(documentOf)

    fun resolve(tracks: Sequence<RescanTrack>): RadioQueue.Serialized? {
        val wanted = documents.values.filterNotNullTo(mutableSetOf())
        if (wanted.isEmpty()) return null
        val matches = mutableMapOf<RescanDocument, RescanTrack>()
        for (track in tracks) {
            if (wanted.remove(track.document)) matches[track.document] = track
            if (wanted.isEmpty()) break
        }
        fun track(id: String) = matches[documents[id]]
        val saved = previous.retainAvailable { track(it) != null }
        val current = saved.currentQueue.getOrNull(saved.currentSongIndex)?.let(::track) ?: return null
        // 文档可能被剪短，且 Android 播放器的 seek 参数为毫秒 Int。
        val position = saved.playedDuration.takeIf { it < current.duration && it <= Int.MAX_VALUE } ?: 0L
        fun newId(id: String) = checkNotNull(track(id)).id
        return saved.copy(
            originalQueue = saved.originalQueue.map(::newId),
            currentQueue = saved.currentQueue.map(::newId),
            playedDuration = position,
        )
    }
}
