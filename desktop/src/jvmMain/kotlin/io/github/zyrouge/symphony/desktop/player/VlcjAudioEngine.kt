package io.github.zyrouge.symphony.desktop.player

import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.nio.file.Path
import kotlin.io.path.extension

class VlcjAudioEngine private constructor(
    factory: MediaPlayerFactory,
    private val eventListener: AudioEngineListener,
) : AudioEngine {
    class Factory : AudioEngineFactory {
        private val runtime = lazy { createVlcFactory() }

        override fun create(listener: AudioEngineListener): AudioEngine =
            VlcjAudioEngine(runtime.value, listener)

        override fun close() {
            if (runtime.isInitialized()) runtime.value.release()
        }
    }

    private val player: MediaPlayer = factory.mediaPlayers().newMediaPlayer()

    init {
        player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = eventListener.onPlaying()
            override fun paused(mediaPlayer: MediaPlayer) = eventListener.onPaused()
            override fun finished(mediaPlayer: MediaPlayer) = eventListener.onEnded()
            override fun error(mediaPlayer: MediaPlayer) = eventListener.onError()
        })
    }

    override fun start(path: Path): Boolean {
        // 使用转义的文件 URI，避免 Windows 盘符、中文和井号被解释为媒体地址的一部分。
        val media = path.toUri().toASCIIString()
        // LibVLC 3 默认解复用器会高估短 MP3 时长，Ogg 定位后也可能提前结束。
        // 优先使用 avformat，插件不可用时仍允许 VLC 自动选择。
        return when (path.extension.lowercase()) {
            "mp3", "ogg", "oga" -> player.media().play(media, ":demux=avformat,any")
            else -> player.media().play(media)
        }
    }

    override fun pause() {
        player.controls().pause()
    }

    override fun resume() {
        player.controls().play()
    }

    override fun stop() {
        player.controls().stop()
    }

    override fun seekTo(positionMs: Long) {
        player.controls().setTime(positionMs)
    }

    override fun setVolume(percent: Int) {
        player.audio().setVolume(percent)
    }

    override fun positionMs(): Long = player.status().time()

    override fun durationMs(): Long = player.status().length()

    override fun release() {
        player.release()
    }
}
