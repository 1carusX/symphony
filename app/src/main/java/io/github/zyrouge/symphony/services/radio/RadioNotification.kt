package io.github.zyrouge.symphony.services.radio

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.zyrouge.symphony.MainActivity
import io.github.zyrouge.symphony.R
import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RadioNotification(private val symphony: Symphony) {
    private val manager = RadioNotificationManager(symphony)

    fun start() {
        manager.prepare()
    }

    fun cancel() {
        manager.cancel()
    }

    suspend fun update(req: RadioSession.UpdateRequest) {
        val notification = NotificationCompat.Builder(
            symphony.applicationContext,
            CHANNEL_ID
        ).run {
            setSmallIcon(R.drawable.material_icon_music_note)
            setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            setContentIntent(
                PendingIntent.getActivity(
                    symphony.applicationContext,
                    0,
                    Intent(symphony.applicationContext, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
            setContentTitle(req.song.title)
            setContentText(req.song.artists.joinToString(", "))
            setLargeIcon(req.artworkBitmap)
            setOngoing(req.isPlaying)
            addAction(
                createAction(
                    R.drawable.material_icon_skip_previous,
                    symphony.t.Previous,
                    RadioSession.ACTION_PREVIOUS
                )
            )
            addAction(
                when {
                    req.isPlaying -> createAction(
                        R.drawable.material_icon_pause,
                        symphony.t.Pause,
                        RadioSession.ACTION_PLAY_PAUSE
                    )

                    else -> createAction(
                        R.drawable.material_icon_play,
                        symphony.t.Play,
                        RadioSession.ACTION_PLAY_PAUSE
                    )
                }
            )
            addAction(
                createAction(
                    R.drawable.material_icon_skip_next,
                    symphony.t.Next,
                    RadioSession.ACTION_NEXT
                )
            )
            addAction(
                createAction(
                    R.drawable.material_icon_stop,
                    symphony.t.Stop,
                    RadioSession.ACTION_STOP
                )
            )
            setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setMediaSession(symphony.radio.session.mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        }
        try {
            val built = notification.build()
            // 封面和通知在后台构造。启动、取消和服务回调在主线程串行处理。
            withContext(Dispatchers.Main.immediate) {
                if (symphony.radio.queue.currentSongId == req.song.id && symphony.radio.isPlaying == req.isPlaying) {
                    manager.notify(built, req.isPlaying)
                }
            }
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            Logger.error("RadioNotification", "更新媒体通知失败", err)
        }
    }

    private fun createAction(icon: Int, title: String, action: String): NotificationCompat.Action {
        return NotificationCompat.Action
            .Builder(icon, title, createActionIntent(action))
            .build()
    }

    private fun createActionIntent(action: String): PendingIntent {
        return PendingIntent.getBroadcast(
            symphony.applicationContext,
            0,
            Intent(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    companion object {
        val CHANNEL_ID = "${R.string.app_name}_media_notification"
        const val NOTIFICATION_ID = 69421
    }
}
