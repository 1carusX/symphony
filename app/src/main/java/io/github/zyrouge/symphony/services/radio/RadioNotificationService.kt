package io.github.zyrouge.symphony.services.radio

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.annotation.MainThread
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.zyrouge.symphony.R

class RadioNotificationService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 系统已经接受前台服务请求。即使队列在等待中被停止，也必须先完成前台握手。
        val latest = request.take()
        val notification = latest?.notification ?: NotificationCompat.Builder(this, RadioNotification.CHANNEL_ID)
            .setSmallIcon(R.drawable.material_icon_music_note)
            .setContentTitle(getString(R.string.app_name))
            .setSilent(true)
            .build()
        ServiceCompat.startForeground(
            this,
            RadioNotification.NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            },
        )
        if (latest?.playing == true) {
            instance = this
        } else {
            // 快速暂停保留普通媒体通知，显式停止则移除通知，不能复活旧曲目。
            stopForeground(if (latest == null) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
            stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        internal val request = PlaybackServiceStart<Notification>()
        private var instance: RadioNotificationService? = null
        internal val running get() = instance != null

        @MainThread
        internal fun stop() {
            request.cancel()
            instance?.let {
                instance = null
                it.stopForeground(STOP_FOREGROUND_REMOVE)
                it.stopSelf()
            }
        }
    }
}
