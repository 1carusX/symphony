package io.github.zyrouge.symphony.services.radio

import io.github.zyrouge.symphony.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** 主线程只取稳定快照。后台按顺序写入，磁盘忙时只保留最新一次请求，含显式清空。 */
internal class QueueCheckpoints(
    scope: CoroutineScope,
    private val snapshot: () -> RadioQueue.Serialized?,
    write: (RadioQueue.Serialized?) -> Unit,
) {
    private val pending = Channel<RadioQueue.Serialized?>(Channel.CONFLATED)
    private var lastPosition = 0L

    init {
        scope.launch(Dispatchers.IO) {
            for (saved in pending) {
                try {
                    write(saved)
                } catch (err: CancellationException) {
                    throw err
                } catch (err: Exception) {
                    Logger.warn("Radio", "保存播放队列失败", err)
                }
            }
        }
    }

    fun onEvent(event: Radio.Events) {
        when (event) {
            Radio.Events.Queue.Modified,
            Radio.Events.Player.Staged,
            Radio.Events.Player.Seeked,
            Radio.Events.Player.Paused -> save()

            else -> Unit
        }
    }

    fun onProgress(played: Long) {
        // 正常播放每 15 秒留一个恢复点，避免对每 100 毫秒的歌词进度做队列拷贝。
        if (played - lastPosition >= 15_000L) save()
    }

    fun save() {
        // 启动扫描、重扫和换队列时短暂没有有效曲目，不能覆盖上次成功的存档。
        val saved = snapshot() ?: return
        if (saved.currentSongIndex !in saved.currentQueue.indices) return
        lastPosition = saved.playedDuration
        pending.trySend(saved)
    }

    fun clear() {
        lastPosition = 0L
        pending.trySend(null)
    }

    fun close() {
        // 关闭输入后仍会写完最后一份快照。
        pending.close()
    }
}
