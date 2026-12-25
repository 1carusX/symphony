package io.github.zyrouge.symphony.desktop.player

import io.github.zyrouge.symphony.services.groove.FileSystemScanner
import java.nio.file.Files
import java.nio.file.Path

class VlcjAudioPlayer(
    private val engineFactory: AudioEngineFactory = VlcjAudioEngine.Factory(),
    private val onStateChanged: (PlaybackState) -> Unit = {},
) : AudioPlayer {
    private val machine = PlaybackStateMachine()
    // 播放命令串行执行。原生回调仅锁定状态，避免停止、释放时与 LibVLC 互相等待。
    private val stateLock = Any()
    private var engine: AudioEngine? = null
    private var current: TrackListener? = null
    private var volume: Int? = null
    private var closed = false

    private inner class TrackListener(val path: Path) : AudioEngineListener {
        override fun onPlaying() = accept(PlaybackEvent.PlayStarted(path))
        override fun onPaused() = accept(PlaybackEvent.PauseRequested(path))
        override fun onEnded() = accept(PlaybackEvent.ReachedEnd(path))
        override fun onError() = accept(PlaybackEvent.Failure(path, PlaybackFailure.PlaybackError))

        private fun accept(event: PlaybackEvent) {
            val next = synchronized(stateLock) {
                // 同一文件重新播放也会生成新监听器，不能仅凭路径判别迟到的事件。
                val previous = machine.state
                if (current !== this || previous is PlaybackState.Failed || previous is PlaybackState.Ended) return
                machine.accept(event).takeUnless { it == previous } ?: return
            }
            onStateChanged(next)
        }
    }

    override val state: PlaybackState
        get() = synchronized(stateLock) { machine.state }

    @Synchronized
    override fun play(path: Path) {
        if (closed) return
        // 先解绑旧曲目，防止切换到已删除的文件后旧音频继续播放。
        stopActiveEngine()
        val absolute = path.toAbsolutePath().normalize()
        if (!Files.exists(absolute)) {
            fail(absolute, PlaybackFailure.FileNotFound)
            return
        }
        if (!Files.isRegularFile(absolute) || !Files.isReadable(absolute)) {
            fail(absolute, PlaybackFailure.Unreadable)
            return
        }
        if (absolute.extensionLower() !in FileSystemScanner.audioExtensions) {
            fail(absolute, PlaybackFailure.UnsupportedFormat)
            return
        }

        val listener = TrackListener(absolute)
        synchronized(stateLock) { current = listener }
        publish(PlaybackEvent.LoadStarted(absolute))
        if (current !== listener) return
        val active = nativeOrNull { engineFactory.create(listener) } ?: run {
            fail(absolute, PlaybackFailure.BackendUnavailable)
            return
        }
        engine = active
        val started = nativeOrNull {
            volume?.let(active::setVolume)
            active.start(absolute)
        }
        if (started != true) {
            stopActiveEngine()
            fail(absolute, PlaybackFailure.PlaybackError)
        }
    }

    @Synchronized
    override fun pause() {
        val listener = current ?: return
        if (state !is PlaybackState.Playing) return
        if (command(AudioEngine::pause) != null) listener.onPaused()
    }

    @Synchronized
    override fun resume() {
        val listener = current ?: return
        if (state !is PlaybackState.Paused) return
        if (command(AudioEngine::resume) != null) listener.onPlaying()
    }

    @Synchronized
    override fun stop() {
        stopActiveEngine()
        publish(PlaybackEvent.Stopped)
    }

    private fun stopActiveEngine() {
        synchronized(stateLock) { current = null }
        val active = engine ?: return
        engine = null
        nativeOrNull { active.stop() }
        nativeOrNull { active.release() }
    }

    @Synchronized
    override fun seekTo(positionMs: Long) {
        command { it.seekTo(positionMs.coerceAtLeast(0L)) }
    }

    @Synchronized
    override fun setVolume(percent: Int) {
        val target = percent.coerceIn(0, 100)
        volume = target
        command { it.setVolume(target) }
    }

    @Synchronized
    override fun positionMs(): Long = command(AudioEngine::positionMs) ?: 0L

    @Synchronized
    override fun durationMs(): Long = command(AudioEngine::durationMs) ?: 0L

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        stopActiveEngine()
        nativeOrNull { engineFactory.close() }
        publish(PlaybackEvent.Stopped)
    }

    private inline fun <T : Any> command(action: (AudioEngine) -> T): T? {
        val active = engine ?: return null
        nativeOrNull { action(active) }?.let { return it }
        val path = current?.path
        stopActiveEngine()
        fail(path, PlaybackFailure.PlaybackError)
        return null
    }

    private inline fun <T> nativeOrNull(action: () -> T): T? = try {
        action()
    } catch (_: RuntimeException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun publish(event: PlaybackEvent) {
        val next = synchronized(stateLock) { machine.accept(event) }
        onStateChanged(next)
    }

    private fun fail(path: Path?, reason: PlaybackFailure) {
        publish(PlaybackEvent.Failure(path, reason))
    }

    private fun Path.extensionLower(): String =
        fileName.toString().substringAfterLast('.', "").lowercase()
}
