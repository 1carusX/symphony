package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.desktop.library.QueueSnapshot
import io.github.zyrouge.symphony.desktop.player.AudioPlayer
import io.github.zyrouge.symphony.desktop.player.DesktopSleepTimer
import io.github.zyrouge.symphony.desktop.player.PlaybackState
import io.github.zyrouge.symphony.desktop.player.VlcjAudioPlayer
import io.github.zyrouge.symphony.ui.contracts.UiLibraryController
import io.github.zyrouge.symphony.ui.contracts.UiLoopMode
import io.github.zyrouge.symphony.ui.contracts.UiPlaybackController
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DesktopUiPlaybackController(
    private val library: UiLibraryController,
    scope: CoroutineScope,
    private val player: AudioPlayer = VlcjAudioPlayer(),
    onExit: () -> Unit = {},
) : UiPlaybackController {
    internal val sleepTimer = DesktopSleepTimer(onExpire = { quit ->
        pause()
        if (quit) onExit()
    })
    private val _queue = MutableStateFlow<List<String>>(emptyList())
    override val queue = _queue.asStateFlow()

    private val _queueIndex = MutableStateFlow(-1)
    override val queueIndex = _queueIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying = _isPlaying.asStateFlow()

    private val _positionMillis = MutableStateFlow(0L)
    override val positionMillis = _positionMillis.asStateFlow()

    private val _durationMillis = MutableStateFlow(0L)
    override val durationMillis = _durationMillis.asStateFlow()

    private val _speed = MutableStateFlow(1f)
    override val speed = _speed.asStateFlow()

    private val _pitch = MutableStateFlow(1f)
    override val pitch = _pitch.asStateFlow()

    private val _loopMode = MutableStateFlow(UiLoopMode.NONE)
    override val loopMode = _loopMode.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    override val shuffleEnabled = _shuffleEnabled.asStateFlow()

    private var originalIndices: List<Int>? = null
    private val _originalQueue = MutableStateFlow<List<String>>(emptyList())
    val originalQueue = _originalQueue.asStateFlow()
    private val _originalIndex = MutableStateFlow(-1)
    val originalIndex = _originalIndex.asStateFlow()

    private var previousState: PlaybackState = PlaybackState.Idle
    private val _failure = MutableStateFlow<PlaybackState.Failed?>(null)
    val failure = _failure.asStateFlow()

    fun dismissFailure() {
        _failure.value = null
    }

    // 待播放状态只保存歌曲和位置，不持有正在播放的解码器。
    private var staged = false
    private var pendingSeek: Long? = null
    private val _volume = MutableStateFlow(80)
    val volume = _volume.asStateFlow()

    fun snapshot() = QueueSnapshot(
        queue = queue.value,
        index = queueIndex.value,
        positionMs = pendingSeek ?: positionMillis.value,
        loopMode = loopMode.value,
        originalIndices = originalIndices,
    )

    /** 只恢复展示状态。第一次主动播放时才创建解码器。 */
    fun restore(snapshot: QueueSnapshot) {
        val songs = library.songs.value.associateBy { it.id }
        val saved = snapshot.reconcile(songs.keys)
        _loopMode.value = saved.loopMode
        // 重扫后若所有曲目都已移除，播放器入口也会消失，不能留下无法取消的退出计时器。
        val current = saved.queue.getOrNull(saved.index) ?: return stop()
        resetPlayback()
        updateQueue(saved)
        val duration = songs.getValue(current).durationMillis.coerceAtLeast(0L)
        _durationMillis.value = duration
        _positionMillis.value = saved.positionMs.takeIf { duration == 0L || it < duration } ?: 0L
        staged = true
    }

    fun reconcileLibrary() {
        // 待播时没有解码器更新时长。同一路径也可能已被较短的音频替换。
        if (staged) return restore(snapshot())
        val ids = library.songs.value.mapTo(mutableSetOf()) { it.id }
        val old = snapshot()
        if (old.queue.all { it in ids }) return
        val saved = old.reconcile(ids)
        if (old.queue.getOrNull(old.index) in ids) updateQueue(saved) else restore(saved)
    }

    private fun updateQueue(saved: QueueSnapshot) {
        _queue.value = saved.queue
        originalIndices = saved.originalIndices
        _shuffleEnabled.value = originalIndices != null
        _originalQueue.value = saved.originalIndices?.let { order ->
            MutableList(saved.queue.size) { "" }.apply {
                order.forEachIndexed { from, to -> this[to] = saved.queue[from] }
            }
        } ?: saved.queue
        selectIndex(saved.index)
    }

    private fun selectIndex(index: Int) {
        _queueIndex.value = index
        _originalIndex.value = originalIndices?.getOrNull(index) ?: index
    }

    private val refreshJob = scope.launch {
        while (isActive) {
            sleepTimer.tick()
            refresh()
            delay(250)
        }
    }

    override fun playQueue(songIds: List<String>, startIndex: Int, shuffle: Boolean) {
        if (songIds.isEmpty()) {
            stop()
            return
        }
        val order = if (shuffle) songIds.indices.shuffled() else null
        updateQueue(
            QueueSnapshot(
                queue = order?.map(songIds::get) ?: songIds.toList(),
                index = if (shuffle) 0 else startIndex.coerceIn(songIds.indices),
                originalIndices = order,
            ),
        )
        playCurrent()
    }

    override fun enqueue(songIds: List<String>) {
        if (songIds.isEmpty()) return
        if (queue.value.isEmpty()) {
            restore(QueueSnapshot(songIds, index = 0, loopMode = loopMode.value))
            return
        }
        originalIndices = originalIndices?.let { it + (it.size until it.size + songIds.size) }
        _queue.value = _queue.value + songIds
        _originalQueue.value = if (originalIndices == null) queue.value else originalQueue.value + songIds
    }

    override fun playAt(index: Int) {
        if (index !in _queue.value.indices) return
        selectIndex(index)
        playCurrent()
    }

    override fun pause() {
        if (staged) return
        if (player.state is PlaybackState.Loading) {
            player.stop()
            staged = true
            pendingSeek = null
            _isPlaying.value = false
            return
        }
        player.pause()
        // 定时器到期与曲终落在同一轮询周期时，暂停优先于自动切歌。
        refresh(autoplay = false)
    }

    override fun resume() {
        if (staged || player.state is PlaybackState.Failed) {
            playCurrent(positionMillis.value)
            return
        }
        player.resume()
        refresh()
    }

    override fun togglePlayPause() {
        when (player.state) {
            is PlaybackState.Playing, is PlaybackState.Loading -> pause()
            else -> resume()
        }
    }

    override fun stop() {
        sleepTimer.clear()
        sleepTimer.setPauseAtEnd(false)
        resetPlayback()
    }

    private fun resetPlayback() {
        dismissFailure()
        staged = false
        pendingSeek = null
        player.stop()
        updateQueue(QueueSnapshot())
        _isPlaying.value = false
        _positionMillis.value = 0
        _durationMillis.value = 0
        previousState = PlaybackState.Idle
    }

    override fun seekTo(positionMillis: Long) {
        if (queueIndex.value !in queue.value.indices) return
        val target = positionMillis.coerceIn(0L, durationMillis.value.takeIf { it > 0 } ?: Long.MAX_VALUE)
        _positionMillis.value = target
        when {
            staged || player.state is PlaybackState.Failed -> Unit
            pendingSeek != null || player.state is PlaybackState.Loading -> pendingSeek = target
            else -> player.seekTo(target)
        }
    }

    override fun skipToNext() {
        val next = _queueIndex.value + 1
        if (next in _queue.value.indices) {
            playAt(next)
        }
    }

    override fun skipToPrevious() {
        val previous = _queueIndex.value - 1
        if (previous in _queue.value.indices) {
            playAt(previous)
        }
    }

    override fun removeQueueItem(index: Int) {
        if (index !in _queue.value.indices) return
        val wasCurrent = index == _queueIndex.value
        val saved = snapshot().retain { it != index }
        val state = player.state
        when {
            saved.queue.isEmpty() -> stop()
            !wasCurrent -> updateQueue(saved)
            state !is PlaybackState.Playing && state !is PlaybackState.Loading -> restore(saved)
            else -> {
                updateQueue(saved)
                playCurrent()
            }
        }
    }

    override fun clearUpNext() {
        val index = _queueIndex.value
        if (index < 0 || index >= _queue.value.lastIndex) return
        updateQueue(snapshot().retain { it <= index })
    }

    override fun setLoopMode(mode: UiLoopMode) {
        _loopMode.value = mode
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        val songs = queue.value
        val index = queueIndex.value
        if (enabled == shuffleEnabled.value || index !in songs.indices) return
        if (enabled) {
            val order = listOf(index) + songs.indices.filter { it != index }.shuffled()
            updateQueue(QueueSnapshot(order.map(songs::get), 0, originalIndices = order))
        } else {
            updateQueue(QueueSnapshot(originalQueue.value, originalIndex.value))
        }
    }

    override fun setSpeed(value: Float) {
        _speed.value = value
    }

    override fun setPitch(value: Float) {
        _pitch.value = value
    }

    fun setVolume(value: Int) {
        _volume.value = value.coerceIn(0, 100)
        player.setVolume(_volume.value)
    }

    fun close() {
        refreshJob.cancel()
        sleepTimer.clear()
        player.close()
    }

    private fun playCurrent(offset: Long = 0L) {
        val songId = _queue.value.getOrNull(_queueIndex.value) ?: return
        val song = library.songs.value.firstOrNull { it.id == songId }
        if (song == null) {
            // 重扫与旧列表的点击交错时，不能让上一首继续在后台播放。
            restore(snapshot().copy(positionMs = 0L))
            return
        }
        dismissFailure()
        staged = false
        pendingSeek = offset.takeIf { it > 0L }
        _positionMillis.value = offset
        _durationMillis.value = song.durationMillis.coerceAtLeast(0L)
        previousState = PlaybackState.Idle
        player.play(Path.of(song.path))
        refresh()
    }

    private fun refresh(autoplay: Boolean = true) {
        if (staged) return
        val state = player.state
        _isPlaying.value = state is PlaybackState.Playing
        if (state is PlaybackState.Failed && state != previousState) {
            _failure.value = state
            pendingSeek = null
        }
        if (state is PlaybackState.Playing && previousState !is PlaybackState.Playing) {
            player.setVolume(volume.value)
        }
        if (state is PlaybackState.Playing || state is PlaybackState.Paused) {
            val duration = player.durationMs()
            if (duration > 0L) _durationMillis.value = duration
            val target = pendingSeek
            if (target != null) {
                // 文件可能已被同名短音频替换，避免恢复到解码器报告的结尾之外。
                val validTarget = if (duration > 0L && target > duration) 0L else target
                _positionMillis.value = validTarget
                player.seekTo(validTarget)
                pendingSeek = null
            } else {
                _positionMillis.value = player.positionMs().coerceAtLeast(0L)
            }
        }

        val endedNow = state is PlaybackState.Ended && previousState !is PlaybackState.Ended
        previousState = state
        if (endedNow) {
            handleEnded(autoplay)
        }
    }

    private fun handleEnded(autoplay: Boolean) {
        val current = queueIndex.value
        if (current !in queue.value.indices) return
        val last = current == queue.value.lastIndex
        val next = when {
            loopMode.value == UiLoopMode.SONG -> current
            last -> 0
            else -> current + 1
        }
        val finishedQueue = last && loopMode.value == UiLoopMode.NONE
        if (sleepTimer.consumePauseAtEnd() || !autoplay || finishedQueue) {
            // 与 Android 一致，曲末暂停时选中下一首，用户按播放后才重新打开解码器。
            restore(snapshot().copy(index = next, positionMs = 0L))
        } else {
            playAt(next)
        }
    }
}
