package io.github.zyrouge.symphony.services.radio

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

object RadioEffects {
    // 淡入淡出只在主线程调度音量指令，具体的播放器调用在音频线程串行执行。
    class Fader(
        private val options: Options,
        private val onUpdate: (Float) -> Unit,
        private val onFinish: () -> Unit,
    ) : Runnable {
        data class Options(
            val from: Float,
            val to: Float,
            val duration: Int,
            val interval: Int = 50,
        )

        private val handler = Handler(Looper.getMainLooper())
        private var startTime = 0L

        fun start() {
            startTime = SystemClock.uptimeMillis()
            handler.post(this)
        }

        override fun run() {
            val elapsed = SystemClock.uptimeMillis() - startTime
            if (elapsed >= options.duration) {
                onUpdate(options.to)
                onFinish()
                return
            }
            val progress = elapsed.toFloat() / options.duration
            onUpdate(options.from + (options.to - options.from) * progress)
            handler.postDelayed(this, options.interval.toLong())
        }

        fun stop() {
            handler.removeCallbacks(this)
        }
    }
}
