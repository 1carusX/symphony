package io.github.zyrouge.symphony.services.radio

/** 由主线程串行提交媒体通知和接收服务回调，启动中的同一请求只保留最新状态。 */
internal class PlaybackServiceStart<T : Any> {
    data class Request<T>(val notification: T, val playing: Boolean)

    private var starting = false
    private var pending: Request<T>? = null

    fun update(
        notification: T,
        playing: Boolean,
        running: Boolean,
        publish: (T) -> Unit,
        start: () -> Unit,
    ) {
        if (running || (!playing && !starting)) {
            // 冷启动恢复的暂停队列只发布普通媒体通知，不申请前台播放服务。
            publish(notification)
            return
        }
        pending = Request(notification, playing)
        if (starting) return
        starting = true
        try {
            start()
        } catch (err: RuntimeException) {
            take()
            throw err
        }
    }

    fun cancel() {
        // Android 可能已经接受启动请求。保留等待标记，回调到达时由服务及时收尾。
        pending = null
    }

    fun take(): Request<T>? {
        starting = false
        return pending.also { pending = null }
    }
}
