package io.github.zyrouge.symphony.services.radio

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Handler
import android.os.Looper
import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.utils.Logger
import java.io.IOException

class RadioPlayer internal constructor(
    private val symphony: Symphony,
    val id: String,
    private val uri: Uri,
    duration: Long,
    looper: Looper,
    private val focus: RadioFocus,
) {
    data class PlaybackPosition(val played: Long, val total: Long) {
        val ratio: Float
            get() = (played.toFloat() / total).takeIf { it.isFinite() } ?: 0f

        companion object {
            val zero = PlaybackPosition(0L, 0L)
        }
    }

    private enum class State {
        Unprepared,
        Preparing,
        Prepared,
        Finished,
        Failed,
        Destroyed,
    }

    // 所有公开状态由主线程维护。UI、队列保存和媒体会话只读快照，永不查询原生播放器。
    private val main = Handler(Looper.getMainLooper())
    private var state = State.Unprepared
    private var fader: RadioEffects.Fader? = null
    private var volume = MAX_VOLUME
    private var seekVersion = 0L
    @Volatile
    private var playVersion = 0L

    internal var onPrepared: (() -> Unit)? = null
    internal var onPlaybackPosition: ((PlaybackPosition) -> Unit)? = null
    internal var onFinish: (() -> Unit)? = null
    internal var onError: ((PlaybackFailure) -> Unit)? = null
    internal var playWhenReady = false
    internal var starting = false
        private set

    val usable get() = state == State.Prepared
    val interrupted get() = state == State.Failed
    val fadePlayback get() = symphony.settings.fadePlayback.value
    var hasPlayedOnce = false
        private set
    var speed = DEFAULT_SPEED
        private set
    var pitch = DEFAULT_PITCH
        private set
    var audioSessionId: Int? = null
        private set
    @Volatile
    var playbackPosition = PlaybackPosition(0L, duration.coerceAtLeast(0L))
        private set
    @Volatile
    var isPlaying = false
        private set

    // 同一个 Looper 串行处理创建、控制、回调和释放。预加载和当前曲目各自拥有独立的消息队列入口。
    private val worker = Handler(looper)
    private var native: MediaPlayer? = null
    private var activeSeek = 0L
    private var seeking = false
    private var started = false
    private var appliedSpeed = DEFAULT_SPEED
    private var appliedPitch = DEFAULT_PITCH

    private fun publish(action: () -> Unit) {
        main.post {
            if (state != State.Destroyed) action()
        }
    }

    private fun command(action: (MediaPlayer) -> Unit) {
        worker.post {
            val target = native ?: return@post
            try {
                action(target)
            } catch (err: Exception) {
                Logger.warn("RadioPlayer", "播放器控制失败", err)
                fail(PlaybackFailure.Output)
            }
        }
    }

    fun prepare() {
        when (state) {
            State.Prepared -> onPrepared?.invoke()
            State.Unprepared -> {
                state = State.Preparing
                worker.post { open() }
            }
            else -> Unit
        }
    }

    private fun open() {
        try {
            val target = MediaPlayer()
            native = target
            target.setOnPreparedListener {
                command { player ->
                    val total = player.duration.toLong()
                    val session = player.audioSessionId
                    publish {
                        if (total > 0L) playbackPosition = playbackPosition.copy(total = total)
                        audioSessionId = session
                        state = State.Prepared
                        onPrepared?.invoke()
                    }
                }
            }
            target.setOnSeekCompleteListener {
                if (native === it) {
                    seeking = false
                    command { player -> sample(player) }
                }
            }
            target.setOnCompletionListener {
                if (native === it) {
                    publish {
                        state = State.Finished
                        isPlaying = false
                        onFinish?.invoke()
                    }
                    release()
                }
            }
            target.setOnErrorListener { player, what, extra ->
                if (native === player) onMediaError(what, extra)
                true
            }
            target.setDataSource(symphony.applicationContext, uri)
            target.prepareAsync()
        } catch (err: Exception) {
            Logger.warn("RadioPlayer", "无法准备曲目", err)
            fail(
                when (err) {
                    is IOException, is SecurityException, is IllegalArgumentException -> PlaybackFailure.Track
                    else -> PlaybackFailure.Output
                }
            )
        }
    }

    internal fun onMediaError(what: Int, extra: Int) {
        if (native == null) return
        Logger.warn("RadioPlayer", "播放失败 $what / $extra")
        fail(playbackFailure(what, extra))
    }

    private fun fail(failure: PlaybackFailure) {
        // 先通知界面，原生服务失联时连 release 也可能迟迟不返回。
        publish {
            state = State.Failed
            starting = false
            isPlaying = false
            audioSessionId = null
            cancelFade()
            onError?.invoke(failure)
        }
        release()
    }

    private fun release() {
        val target = native ?: return
        native = null
        worker.removeCallbacksAndMessages(null)
        try {
            target.release()
        } catch (err: Exception) {
            Logger.warn("RadioPlayer", "释放播放器失败", err)
        }
    }

    fun destroy() {
        if (state == State.Destroyed) return
        state = State.Destroyed
        playVersion++
        isPlaying = false
        cancelFade()
        main.removeCallbacksAndMessages(null)
        worker.removeCallbacksAndMessages(null)
        worker.post { release() }
    }

    internal fun start(onResult: (Boolean) -> Unit) {
        if (!usable || isPlaying || starting) return
        val version = ++playVersion
        starting = true
        val required = symphony.settings.requireAudioFocus.value
        val rate = speed
        val tone = pitch
        command { player ->
            if (version != playVersion) return@command
            val granted = focus.requestFocus() || !required
            if (version != playVersion) return@command
            if (granted) {
                player.start()
                started = true
                applyParams(player, rate, tone)
            }
            // 只在原生调用成功后发布播放态。焦点请求返回时，用户可能已经暂停或切歌。
            publish {
                if (version != playVersion) return@publish
                starting = false
                isPlaying = granted
                playWhenReady = granted
                if (granted) {
                    hasPlayedOnce = true
                    if (speed != rate || pitch != tone) updateParams()
                    worker.post(tick)
                }
                onResult(granted)
            }
        }
    }

    internal fun pause(abandonFocus: Boolean, onPositionSettled: () -> Unit) {
        val version = ++playVersion
        starting = false
        isPlaying = false
        worker.removeCallbacks(tick)
        command { player ->
            if (started) {
                player.pause()
                started = false
                sample(player)
                publish { if (version == playVersion) onPositionSettled() }
            }
            if (abandonFocus) focus.abandonFocus()
        }
    }

    // 切歌时先记录待恢复位置。异步准备完成前退到后台也不能把它写回零。
    internal fun rememberPosition(position: Long) {
        val limit = playbackPosition.total.takeIf { it > 0L } ?: Int.MAX_VALUE.toLong()
        playbackPosition = playbackPosition.copy(played = position.coerceIn(0L, limit))
    }

    fun seek(position: Long) {
        rememberPosition(position)
        onPlaybackPosition?.invoke(playbackPosition)
        if (!usable) return
        val version = ++seekVersion
        val target = playbackPosition.played
        command { player ->
            seeking = true
            activeSeek = version
            player.seekTo(target, MediaPlayer.SEEK_CLOSEST)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!isPlaying || native == null) return
            command { if (started) sample(it) }
            worker.postDelayed(this, 100L)
        }
    }

    private fun sample(player: MediaPlayer) {
        if (seeking) return
        val version = activeSeek
        val position = player.currentPosition.toLong()
        publish {
            if (version == seekVersion && position >= 0L) {
                rememberPosition(position)
                onPlaybackPosition?.invoke(playbackPosition)
            }
        }
    }

    fun changeVolume(to: Float, forceFade: Boolean = false, onFinish: () -> Unit) {
        cancelFade()
        if (to == volume || (!forceFade && !fadePlayback)) {
            if (to != volume) changeVolumeInstant(to)
            onFinish()
            return
        }
        val duration = (symphony.settings.fadePlaybackDuration.value * 1000).toInt()
        fader = RadioEffects.Fader(
            RadioEffects.Fader.Options(volume, to, duration),
            onUpdate = ::changeVolumeInstant,
            onFinish = {
                fader = null
                onFinish()
            },
        ).also { it.start() }
    }

    internal fun cancelFade() {
        fader?.stop()
        fader = null
    }

    fun changeVolumeInstant(to: Float) {
        volume = to
        command { it.setVolume(to, to) }
    }

    fun changeSpeed(to: Float) {
        speed = to
        updateParams()
    }

    fun changePitch(to: Float) {
        pitch = to
        updateParams()
    }

    private fun updateParams() {
        // 暂停时设置非零变速会导致 MediaPlayer 自动开始播放，延迟到下次启动。
        if (!isPlaying) return
        val rate = speed
        val tone = pitch
        command { applyParams(it, rate, tone) }
    }

    private fun applyParams(player: MediaPlayer, rate: Float, tone: Float) {
        if (rate == appliedSpeed && tone == appliedPitch) return
        // 同时写入两项，不向音频服务读回旧参数。默认播放不产生参数请求。
        player.playbackParams = PlaybackParams().allowDefaults().setSpeed(rate).setPitch(tone)
        appliedSpeed = rate
        appliedPitch = tone
    }

    companion object {
        const val MIN_VOLUME = 0f
        const val MAX_VOLUME = 1f
        const val DUCK_VOLUME = 0.2f
        const val DEFAULT_SPEED = 1f
        const val DEFAULT_PITCH = 1f
    }
}
