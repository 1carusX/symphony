package io.github.zyrouge.symphony.desktop.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 与播放器共用一次轮询，避免重复启动的定时任务在窗口关闭后继续工作。 */
internal class DesktopSleepTimer(
    private val onExpire: (quit: Boolean) -> Unit,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    data class Running(val duration: Long, val endsAt: Long, val quit: Boolean)

    private val _running = MutableStateFlow<Running?>(null)
    val running = _running.asStateFlow()
    private val _pauseAtEnd = MutableStateFlow(false)
    val pauseAtEnd = _pauseAtEnd.asStateFlow()

    fun setPauseAtEnd(enabled: Boolean) {
        _pauseAtEnd.value = enabled
    }

    fun consumePauseAtEnd(): Boolean {
        val pause = _pauseAtEnd.value
        _pauseAtEnd.value = false
        return pause
    }

    fun start(minutes: Int, quit: Boolean) {
        require(minutes > 0)
        val duration = minutes * 60_000L
        _running.value = Running(duration, nowMs() + duration, quit)
    }

    fun remaining(timer: Running) = (timer.endsAt - nowMs()).coerceAtLeast(0L)

    fun extend(minutes: Int) {
        require(minutes > 0)
        val current = running.value ?: return
        val now = nowMs()
        val duration = (current.endsAt - now).coerceAtLeast(0L) + minutes * 60_000L
        _running.value = Running(duration, now + duration, current.quit)
    }

    fun setQuit(quit: Boolean) {
        _running.value = running.value?.copy(quit = quit)
    }

    fun clear() {
        _running.value = null
    }

    fun tick(now: Long = nowMs()) {
        val current = running.value ?: return
        if (now >= current.endsAt) {
            clear()
            onExpire(current.quit)
        }
    }
}
