package io.github.zyrouge.symphony.services.radio

import android.media.MediaPlayer

internal enum class PlaybackFailure {
    Output,
    Track,
}

internal fun playbackFailure(what: Int, extra: Int): PlaybackFailure {
    // Android 11 在 AudioFlinger 崩溃后会把 NO_INIT 当作普通播放器错误上报。
    // 服务失联、超时和播放参数被拒都不足以认定文件损坏，保留当前位置供手动重试。
    return when {
        what == MediaPlayer.MEDIA_ERROR_SERVER_DIED -> PlaybackFailure.Output
        extra == -19 || extra == -32 || extra == MediaPlayer.MEDIA_ERROR_TIMED_OUT -> PlaybackFailure.Output
        what == MediaPlayer.MEDIA_ERROR_UNKNOWN && extra == -22 -> PlaybackFailure.Output
        else -> PlaybackFailure.Track
    }
}
