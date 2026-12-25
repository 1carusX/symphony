package io.github.zyrouge.symphony.services.radio

import android.app.Notification
import android.content.Intent
import androidx.annotation.MainThread
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import io.github.zyrouge.symphony.R
import io.github.zyrouge.symphony.Symphony

class RadioNotificationManager(symphony: Symphony) {
    private val context = symphony.applicationContext
    private val manager = NotificationManagerCompat.from(context)

    fun prepare() {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(
                RadioNotification.CHANNEL_ID,
                NotificationManagerCompat.IMPORTANCE_LOW,
            ).run {
                setName(context.getString(R.string.app_name))
                setLightsEnabled(false)
                setVibrationEnabled(false)
                setShowBadge(false)
                build()
            }
        )
    }

    @MainThread
    fun cancel() {
        RadioNotificationService.stop()
        // notify 和 startForeground 使用的都是不带标签的通知。
        manager.cancel(RadioNotification.NOTIFICATION_ID)
    }

    @MainThread
    fun notify(notification: Notification, playing: Boolean) {
        RadioNotificationService.request.update(
            notification, playing, RadioNotificationService.running, ::publish,
        ) {
            context.startForegroundService(Intent(context, RadioNotificationService::class.java))
        }
    }

    private fun publish(notification: Notification) {
        try {
            manager.notify(RadioNotification.NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // 通知权限被拒时，媒体会话仍可独立提供控制。
        }
    }
}
