package io.github.zyrouge.symphony.services.groove.repositories

import io.github.zyrouge.symphony.utils.concurrentSetOf
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 艺术家和专辑艺术家各持有独立索引，列表计数与详情使用同一批去重后的 ID。 */
internal class ArtistIndex<T : Any>(private val create: (String, Int, Int) -> T) {
    private class Entry<T>(val value: T, val ids: Membership)
    private class Membership {
        val songs = concurrentSetOf<String>()
        val albums = concurrentSetOf<String>()
    }

    private val entries = ConcurrentHashMap<String, Entry<T>>()
    private val names = MutableStateFlow(emptyList<String>())
    private val size = MutableStateFlow(0)
    val all = names.asStateFlow()
    val count = size.asStateFlow()

    fun add(name: String, songId: String, albumId: String?) {
        var added = false
        entries.compute(name) { _, old ->
            added = old == null
            val ids = old?.ids ?: Membership()
            ids.songs.add(songId)
            if (albumId != null) ids.albums.add(albumId)
            Entry(create(name, ids.albums.size, ids.songs.size), ids)
        }
        if (added) {
            names.update { it + name }
            size.update { entries.size }
        }
    }

    fun reset() {
        entries.clear()
        names.value = emptyList()
        size.value = 0
    }

    operator fun get(name: String): T? = entries[name]?.value
    fun values() = entries.values.map { it.value }
    fun albumIds(name: String) = entries[name]?.ids?.albums?.toList().orEmpty()
    fun songIds(name: String) = entries[name]?.ids?.songs?.toList().orEmpty()
    fun artworkSongId(name: String) = entries[name]?.ids?.songs?.firstOrNull()
}
