package io.github.zyrouge.symphony.services.radio

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import androidx.annotation.VisibleForTesting
import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.SymphonyHooks
import io.github.zyrouge.symphony.services.groove.Song
import io.github.zyrouge.symphony.utils.Eventer
import io.github.zyrouge.symphony.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.Date
import java.util.Timer

class Radio(private val symphony: Symphony) : SymphonyHooks {
    sealed class Events {
        sealed class Player : Events() {
            object Staged : Player()
            object Started : Player()
            object Stopped : Player()
            object Paused : Player()
            object Resumed : Player()
            object Seeked : Player()
            object Ended : Player()
        }

        sealed class Queue : Events() {
            object Modified : Queue()
            object IndexChanged : Queue()
            object Cleared : Queue()
        }

        sealed class QueueOption : Events() {
            object LoopModeChanged : QueueOption()
            object ShuffleModeChanged : QueueOption()
            object SleepTimerChanged : QueueOption()
            object SpeedChanged : QueueOption()
            object PitchChanged : QueueOption()
            object PauseOnCurrentSongEndChanged : QueueOption()
        }
    }

    data class SleepTimer(
        val duration: Long,
        val endsAt: Long,
        val timer: Timer,
        var quitOnEnd: Boolean,
    )

    private val checkpoints = QueueCheckpoints(
        symphony.groove.coroutineScope,
        ::snapshotQueue,
        symphony.settings::saveSongQueue,
    )
    val onUpdate = Eventer<Events>()
    val queue = RadioQueue(symphony)
    val shorty = RadioShorty(symphony)
    val session = RadioSession(symphony)
    var observatory = RadioObservatory(symphony)

    private val main = Handler(Looper.getMainLooper())
    @VisibleForTesting
    internal val media = Handler(HandlerThread("Symphony-Radio").apply { start() }.looper)
    private val focus = RadioFocus(symphony)
    private val fading = mutableSetOf<RadioPlayer>()
    private val nativeReceiver = RadioNativeReceiver(symphony)
    @Volatile
    @get:VisibleForTesting
    internal var player: RadioPlayer? = null
        private set
    private var nextPlayer: RadioPlayer? = null
    internal val queueRestore = QueueRestore { saved, source ->
        if (player == null && queue.isEmpty()) queue.restore(saved, source)
    }

    val hasPlayer get() = player != null
    internal val playRequested get() = player?.playWhenReady == true
    internal val interrupted get() = player?.interrupted == true
    val isPlaying get() = player?.isPlaying == true
    val currentPlaybackPosition get() = player?.playbackPosition
    val currentSpeed get() = player?.speed ?: RadioPlayer.DEFAULT_SPEED
    val currentPitch get() = player?.pitch ?: RadioPlayer.DEFAULT_PITCH
    val audioSessionId get() = player?.audioSessionId
    val onPlaybackPositionUpdate = Eventer<RadioPlayer.PlaybackPosition>()

    var persistedSpeed = RadioPlayer.DEFAULT_SPEED
    var persistedPitch = RadioPlayer.DEFAULT_PITCH
    var sleepTimer: SleepTimer? = null
    var pauseOnCurrentSongEnd = false

    init {
        nativeReceiver.start()
        onUpdate.subscribe(this::watchQueueUpdates)
        onUpdate.subscribe(checkpoints::onEvent)
        onPlaybackPositionUpdate.subscribe { checkpoints.onProgress(it.played) }
    }

    fun ready() {
        attachGrooveListener()
        session.start()
        observatory.start()
    }

    fun destroy() {
        checkpoints.save()
        checkpoints.close()
        stop(clearSavedQueue = false)
        main.removeCallbacksAndMessages(null)
        fading.forEach { it.destroy() }
        fading.clear()
        media.looper.quitSafely()
        observatory.destroy()
        session.destroy()
        nativeReceiver.destroy()
    }

    data class PlayOptions(
        val index: Int = 0,
        val autostart: Boolean = true,
        val startPosition: Long? = null,
    )

    fun play(options: PlayOptions) {
        queueRestore.cancel()
        stopCurrentSong()
        if (queue.isEmpty()) {
            stop()
            return
        }
        // 删除了末项时回到首项并保持暂停，不能用越界下标再次进入错误恢复。
        val request = if (queue.hasSongAt(options.index)) options else PlayOptions(autostart = false)
        queue.currentSongIndex = request.index
        val id = queue.currentSongId ?: return
        val song = symphony.groove.song.get(id)
        if (song == null) {
            skipUnavailable(id)
            return
        }
        val prepared = nextPlayer
        nextPlayer = null
        val current = if (prepared != null && prepared.id == id && !prepared.interrupted) {
            prepared
        } else {
            prepared?.destroy()
            createPlayer(song)
        }
        player = current
        current.playWhenReady = request.autostart
        request.startPosition?.let { current.rememberPosition(it) }
        current.onPrepared = {
            // 准备期间用户可能已经暂停或拖动过进度条。
            val startPosition = current.playbackPosition.played
            if (startPosition > 0L) seek(startPosition)
            setSpeed(persistedSpeed, true)
            setPitch(persistedPitch, true)
            if (current.playWhenReady) start()
        }
        current.onPlaybackPosition = { onPlaybackPositionUpdate.dispatch(it) }
        current.onFinish = { onSongFinish(SongFinishSource.Finish, current.playWhenReady) }
        current.onError = { failure -> handleFailure(current, failure) }
        current.prepare()
        prepareNextPlayer()
        onPlaybackPositionUpdate.dispatch(current.playbackPosition)
        onUpdate.dispatch(Events.Player.Staged)
    }

    private fun createPlayer(song: Song) =
        RadioPlayer(symphony, song.id, song.uri, song.duration, media.looper, focus)

    private fun handleFailure(failed: RadioPlayer, failure: PlaybackFailure) {
        if (failed !== player) return
        val playing = failed.playWhenReady
        failed.playWhenReady = false
        when {
            failure == PlaybackFailure.Output -> {
                // 输出故障不能用下一首验证。丢弃预加载实例，保留队列和位置，等待用户主动重试。
                discardPreload()
                abandonFocus()
                onUpdate.dispatch(Events.Player.Paused)
            }
            !playing -> skipUnavailable(failed.id)
            else -> onSongFinish(SongFinishSource.Exception)
        }
    }

    // 失联或无法解码的暂停条目不能触发自动播放，异步清理时用户的新操作优先。
    private fun skipUnavailable(id: String) {
        val previous = snapshotQueue() ?: return
        stop(clearSavedQueue = false)
        // 只有本次解码失败且已无可播项时才清除旧存档。扫描未完成或新点播接管时不清除。
        val restore = queueRestore.request(onEmpty = checkpoints::clear)
        symphony.groove.coroutineScope.launch {
            val remaining = previous.retainAvailable { it != id && symphony.groove.song.get(it) != null }
            withContext(Dispatchers.Main.immediate) { restore(remaining) }
        }
    }

    private fun discardPreload() {
        nextPlayer?.destroy()
        nextPlayer = null
    }

    private fun prepareNextPlayer() {
        if (player == null) return
        if (player?.interrupted == true || !symphony.settings.gaplessPlayback.value) {
            discardPreload()
            return
        }
        val (index) = getNextSong(SongFinishSource.Finish)
        val song = queue.getSongIdAt(index)?.let { symphony.groove.song.get(it) }
        if (song != null && song.id == nextPlayer?.id) return
        discardPreload()
        if (song == null) return
        val preload = createPlayer(song)
        nextPlayer = preload
        preload.onError = { if (nextPlayer === preload) discardPreload() }
        preload.prepare()
    }

    fun resume() {
        val current = player ?: return
        if (current.interrupted) {
            play(PlayOptions(index = queue.currentSongIndex, startPosition = current.playbackPosition.played))
            return
        }
        if (current.playWhenReady) return
        current.playWhenReady = true
        if (current.isPlaying) {
            // 淡出尚未结束便再次点播放时，只撤销淡出。
            restoreVolume()
        } else if (current.usable) {
            start()
        }
    }

    private fun start() {
        val current = player ?: return
        val started = !current.hasPlayedOnce
        if (current.fadePlayback) current.changeVolumeInstant(RadioPlayer.MIN_VOLUME)
        current.changeVolume(RadioPlayer.MAX_VOLUME) {}
        current.start { granted ->
            if (player === current) {
                onUpdate.dispatch(
                    when {
                        !granted -> Events.Player.Paused
                        started -> Events.Player.Started
                        else -> Events.Player.Resumed
                    }
                )
            }
        }
    }

    fun pause() = pause {}

    private fun pause(forceFade: Boolean = false, onFinish: () -> Unit) {
        val current = player ?: return
        if (!current.playWhenReady) return
        current.playWhenReady = false
        if (!current.isPlaying) {
            if (current.starting) pausePlayer(current, abandonFocus = true)
            else onUpdate.dispatch(Events.Player.Paused)
            onFinish()
            return
        }
        current.changeVolume(RadioPlayer.MIN_VOLUME, forceFade) {
            if (current === player && !current.playWhenReady) {
                pausePlayer(current, abandonFocus = true)
                onFinish()
            }
        }
    }

    private fun pausePlayer(current: RadioPlayer, abandonFocus: Boolean) {
        val last = current.playbackPosition
        current.pause(abandonFocus) {
            if (player === current && current.playbackPosition != last) {
                onUpdate.dispatch(Events.Player.Seeked)
            }
        }
        // 即使底层 pause 正在等待系统服务，也要立刻更新界面并保存最后的已知进度。
        onUpdate.dispatch(Events.Player.Paused)
    }

    fun pauseInstant() {
        val current = player ?: return
        current.playWhenReady = false
        current.cancelFade()
        if (current.isPlaying || current.starting) pausePlayer(current, abandonFocus = false)
    }

    private fun abandonFocus() {
        media.post {
            try {
                focus.abandonFocus()
            } catch (err: RuntimeException) {
                Logger.warn("Radio", "释放音频焦点失败", err)
            }
        }
    }

    fun stop(ended: Boolean = true, clearSavedQueue: Boolean = ended) {
        queueRestore.cancel()
        if (clearSavedQueue) checkpoints.clear()
        if (player != null) abandonFocus()
        stopCurrentSong()
        discardPreload()
        queue.reset()
        clearSleepTimer()
        persistedSpeed = RadioPlayer.DEFAULT_SPEED
        persistedPitch = RadioPlayer.DEFAULT_PITCH
        if (ended) onUpdate.dispatch(Events.Player.Ended)
    }

    fun jumpTo(index: Int) = play(PlayOptions(index = index))
    fun jumpToPrevious() = jumpTo(queue.currentSongIndex - 1)
    fun jumpToNext() = jumpTo(queue.currentSongIndex + 1)
    fun canJumpToPrevious() = queue.hasSongAt(queue.currentSongIndex - 1)
    fun canJumpToNext() = queue.hasSongAt(queue.currentSongIndex + 1)

    fun seek(position: Long) {
        player?.let {
            it.seek(position)
            onUpdate.dispatch(Events.Player.Seeked)
        }
    }

    fun duck() {
        player?.let {
            it.changeVolume(RadioPlayer.DUCK_VOLUME) {}
        }
    }

    fun restoreVolume() {
        player?.let {
            it.changeVolume(RadioPlayer.MAX_VOLUME) {}
        }
    }

    fun setSpeed(speed: Float, persist: Boolean) {
        player?.let {
            it.changeSpeed(speed)
            if (persist) {
                persistedSpeed = speed
            }
            onUpdate.dispatch(Events.QueueOption.SpeedChanged)
        }
    }

    fun setPitch(pitch: Float, persist: Boolean) {
        player?.let {
            it.changePitch(pitch)
            if (persist) {
                persistedPitch = pitch
            }
            onUpdate.dispatch(Events.QueueOption.PitchChanged)
        }
    }

    fun setSleepTimer(
        duration: Long,
        quitOnEnd: Boolean,
    ) {
        val endsAt = System.currentTimeMillis() + duration
        val timer = Timer()
        timer.schedule(
            kotlin.concurrent.timerTask {
                main.post {
                    val active = sleepTimer?.takeIf { it.timer === timer } ?: return@post
                    clearSleepTimer()
                    pause(forceFade = true) {
                        if (active.quitOnEnd) symphony.closeApp?.invoke()
                    }
                }
            },
            Date.from(Instant.ofEpochMilli(endsAt)),
        )
        clearSleepTimer()
        sleepTimer = SleepTimer(
            duration = duration,
            endsAt = endsAt,
            timer = timer,
            quitOnEnd = quitOnEnd,
        )
        onUpdate.dispatch(Events.QueueOption.SleepTimerChanged)
    }

    fun clearSleepTimer() {
        sleepTimer?.timer?.cancel()
        sleepTimer = null
        onUpdate.dispatch(Events.QueueOption.SleepTimerChanged)
    }

    @JvmName("setPauseOnCurrentSongEndTo")
    fun setPauseOnCurrentSongEnd(value: Boolean) {
        pauseOnCurrentSongEnd = value
        onUpdate.dispatch(Events.QueueOption.PauseOnCurrentSongEndChanged)
    }

    private fun stopCurrentSong() {
        val previous = player ?: return
        player = null
        // 旧曲淡出期间到达的准备、错误或完成回调不得控制新曲目。
        previous.onPrepared = null
        previous.onPlaybackPosition = null
        previous.onFinish = null
        previous.onError = null
        if (previous.isPlaying && previous.fadePlayback) {
            fading += previous
            fun finishFade() {
                fading -= previous
                previous.destroy()
            }
            previous.onError = { finishFade() }
            previous.changeVolume(RadioPlayer.MIN_VOLUME, onFinish = ::finishFade)
        } else {
            previous.destroy()
        }
        onUpdate.dispatch(Events.Player.Stopped)
    }

    private enum class SongFinishSource {
        Finish,
        Exception,
    }

    private fun onSongFinish(source: SongFinishSource, continuePlaying: Boolean = true) {
        stopCurrentSong()
        if (source == SongFinishSource.Exception) queue.discardCurrent()
        if (queue.isEmpty()) {
            stop()
            return
        }
        var (nextSongIndex, autostart) = getNextSong(source)
        if (pauseOnCurrentSongEnd) {
            autostart = false
            setPauseOnCurrentSongEnd(false)
        }
        play(PlayOptions(nextSongIndex, autostart = continuePlaying && autostart))
    }

    private fun getNextSong(source: SongFinishSource): Pair<Int, Boolean> {
        if (queue.isEmpty()) {
            return -1 to false
        }
        var autostart: Boolean
        var nextSongIndex: Int
        when (queue.currentLoopMode) {
            RadioQueue.LoopMode.Song -> {
                nextSongIndex = queue.currentSongIndex
                autostart = source == SongFinishSource.Finish
                if (!queue.hasSongAt(nextSongIndex)) {
                    nextSongIndex = 0
                    autostart = false
                }
            }

            else -> {
                nextSongIndex = when (source) {
                    SongFinishSource.Finish -> queue.currentSongIndex + 1
                    SongFinishSource.Exception -> queue.currentSongIndex
                }
                autostart = true
                if (!queue.hasSongAt(nextSongIndex)) {
                    nextSongIndex = 0
                    autostart = queue.currentLoopMode == RadioQueue.LoopMode.Queue
                }
            }
        }
        return nextSongIndex to autostart
    }

    private fun attachGrooveListener() {
        val restore = queueRestore.request()
        symphony.groove.coroutineScope.launch {
            symphony.groove.readyDeferred.await()
            val saved = symphony.settings.previousSongQueue?.retainAvailable {
                symphony.groove.song.get(it) != null
            }
            withContext(Dispatchers.Main.immediate) { restore(saved) }
        }
    }

    internal fun watchQueueUpdates(event: Events) {
        if (event !is Events.Queue) {
            return
        }
        prepareNextPlayer()
    }

    override fun onSymphonyReady() {
        ready()
    }

    override fun onSymphonyDestroy() {
        destroy()
    }

    override fun onSymphonyActivityPause() {
        checkpoints.save()
    }

    override fun onSymphonyActivityDestroy() {
        checkpoints.save()
    }

    internal fun snapshotQueue(): RadioQueue.Serialized? =
        if (queue.isEmpty()) null else RadioQueue.Serialized.create(
            queue = queue,
            playbackPosition = currentPlaybackPosition ?: RadioPlayer.PlaybackPosition.zero,
        )
}
