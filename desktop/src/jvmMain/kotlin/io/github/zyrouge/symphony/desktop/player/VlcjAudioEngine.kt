package io.github.zyrouge.symphony.desktop.player

import com.sun.jna.Library
import com.sun.jna.Native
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
        private val runtime = lazy { createFactory() }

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

    override fun start(path: Path): Boolean = when (path.extension.lowercase()) {
        // LibVLC 3 默认解复用器会高估短 MP3 时长，Ogg 定位后也可能提前结束。
        // 优先使用 avformat，插件不可用时仍允许 VLC 自动选择。
        "mp3", "ogg", "oga" -> player.media().play(path.toString(), ":demux=avformat,any")
        else -> player.media().play(path.toString())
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

    private companion object {
        fun createFactory(): MediaPlayerFactory {
            val bundled = System.getProperty("symphony.vlc.path")?.takeIf { it.isNotBlank() }
                ?: System.getenv("SYMPHONY_VLC_PATH")?.takeIf { it.isNotBlank() }
            if (bundled == null) {
                return MediaPlayerFactory("--quiet")
            }
            System.setProperty("jna.library.path", bundled)
            LibC.setenv("VLC_PLUGIN_PATH", "$bundled/../vlc/plugins", 1)
            return MediaPlayerFactory("--quiet")
        }
    }

    private interface LibC : Library {
        fun setenv(name: String, value: String, overwrite: Int): Int

        companion object : LibC by Native.load("c", LibC::class.java)
    }
}
