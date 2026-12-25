package io.github.zyrouge.symphony.desktop.player

import java.nio.file.Path

/** 每次播放单独绑定监听器，底层运行时由工厂复用，播放器关闭时统一释放。 */
fun interface AudioEngineFactory : AutoCloseable {
    fun create(listener: AudioEngineListener): AudioEngine
    override fun close() = Unit
}

interface AudioEngineListener {
    fun onPlaying()
    fun onPaused()
    fun onEnded()
    fun onError()
}

interface AudioEngine {
    fun start(path: Path): Boolean
    fun pause()
    fun resume()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setVolume(percent: Int)
    fun positionMs(): Long
    fun durationMs(): Long
    fun release()
}
