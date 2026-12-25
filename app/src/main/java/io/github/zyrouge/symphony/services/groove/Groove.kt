package io.github.zyrouge.symphony.services.groove

import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.SymphonyHooks
import io.github.zyrouge.symphony.services.groove.repositories.AlbumArtistRepository
import io.github.zyrouge.symphony.services.groove.repositories.AlbumRepository
import io.github.zyrouge.symphony.services.groove.repositories.ArtistRepository
import io.github.zyrouge.symphony.services.groove.repositories.GenreRepository
import io.github.zyrouge.symphony.services.groove.repositories.PlaylistRepository
import io.github.zyrouge.symphony.services.groove.repositories.SongRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class Groove(private val symphony: Symphony) : SymphonyHooks {
    enum class Kind {
        SONG,
        ALBUM,
        ARTIST,
        ALBUM_ARTIST,
        GENRE,
        PLAYLIST,
    }

    val coroutineScope = CoroutineScope(Dispatchers.Default)
    var readyDeferred = CompletableDeferred<Boolean>()
    private val scanLock = Mutex()
    private val _restoringQueue = MutableStateFlow(false)
    internal val restoringQueue = _restoringQueue.asStateFlow()

    val exposer = MediaExposer(symphony)
    val song = SongRepository(symphony)
    val album = AlbumRepository(symphony)
    val artist = ArtistRepository(symphony)
    val albumArtist = AlbumArtistRepository(symphony)
    val genre = GenreRepository(symphony)
    val playlist = PlaylistRepository(symphony)

    private suspend fun fetch() {
        coroutineScope.launch {
            awaitAll(
                async { exposer.fetch() },
                async { playlist.fetch() },
            )
        }.join()
    }

    private suspend fun reset() {
        coroutineScope.launch {
            awaitAll(
                async { exposer.reset() },
                async { albumArtist.reset() },
                async { album.reset() },
                async { artist.reset() },
                async { genre.reset() },
                async { playlist.reset() },
                async { song.reset() },
            )
        }.join()
    }

    private suspend fun clearCache() {
        symphony.database.songCache.clear()
        symphony.database.artworkCache.clear()
        symphony.database.lyricsCache.clear()
    }

    data class FetchOptions(
        val resetInMemoryCache: Boolean = false,
        val resetPersistentCache: Boolean = false,
    )

    fun fetch(options: FetchOptions) {
        coroutineScope.launch {
            scanLock.withLock {
                if (options.resetInMemoryCache) reset()
                if (options.resetPersistentCache) clearCache()
                fetch()
            }
        }
    }

    /** 仅供手动重扫。更换目录或清理缓存仍由 fetch 处理，不恢复旧曲库的队列。 */
    fun rescan() {
        coroutineScope.launch(Dispatchers.Main.immediate) {
            // 忽略重复点击，避免第二次扫描在第一次恢复前再次清空队列。
            if (!readyDeferred.isCompleted || !scanLock.tryLock()) return@launch
            try {
                val radio = symphony.radio
                val previous = radio.snapshotQueue()
                val source = radio.queue.currentSource
                // 从停止前一直保留到恢复完成，跨过重置与重新扫描之间的间隙。
                _restoringQueue.value = previous != null && previous.currentSongIndex in previous.currentQueue.indices
                radio.stop(clearSavedQueue = false)
                val restore = radio.queueRestore.request(source)
                val updated = withContext(Dispatchers.Default) {
                    val pending = previous?.let { saved ->
                        RescanQueue(saved) { id -> song.get(id)?.document() }
                    }
                    reset()
                    fetch()
                    // 只遍历仓库已发布的列表，避免额外复制整张曲库或按重名文件误配。
                    pending?.resolve(song.all.value.asSequence().mapNotNull { id ->
                        song.get(id)?.let { RescanTrack(it.id, it.document(), it.duration) }
                    })
                }
                restore(updated)
            } finally {
                _restoringQueue.value = false
                scanLock.unlock()
            }
        }
    }

    private fun Song.document() = RescanDocument(uri.toString(), path)

    override fun onSymphonyReady() {
        coroutineScope.launch {
            scanLock.withLock {
                fetch()
                readyDeferred.complete(true)
            }
        }
    }
}
