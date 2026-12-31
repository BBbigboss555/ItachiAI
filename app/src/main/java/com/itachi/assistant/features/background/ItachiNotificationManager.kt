package com.itachi.assistant.features.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.itachi.assistant.MainActivity
import com.itachi.assistant.R
import com.itachi.assistant.core.common.AssistantState
import com.itachi.assistant.core.common.AssistantRuntimeSnapshot
import com.itachi.assistant.core.permissions.PermissionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ItachiNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionManager: PermissionManager
) {
    private val systemManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureChannels()
    }

    fun ensureChannels() {
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.notification_channel_service),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_service_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val recoveryChannel = NotificationChannel(
            CHANNEL_RECOVERY,
            context.getString(R.string.notification_channel_recovery),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_recovery_desc)
            setShowBadge(true)
        }

        systemManager.createNotificationChannel(serviceChannel)
        systemManager.createNotificationChannel(recoveryChannel)
    }

    fun buildServiceNotification(snapshot: AssistantRuntimeSnapshot): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(MainActivity.EXTRA_OPEN_VOICE_CONVERSATION, false)
        }
        val openPending = PendingIntent.getActivity(
            context,
            REQ_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val startPending = serviceActionPendingIntent(
            ItachiForegroundService.ACTION_RESUME,
            REQ_START
        )
        val pausePending = serviceActionPendingIntent(
            ItachiForegroundService.ACTION_PAUSE,
            REQ_PAUSE
        )
        val stopPending = serviceActionPendingIntent(
            ItachiForegroundService.ACTION_STOP,
            REQ_STOP
        )

        val title = "ITACHI AI • ${snapshot.state.displayLabel}"
        val content = when {
            snapshot.isPrivacyPaused -> "Microphone paused by privacy switch"
            snapshot.statusDetail.isNotBlank() -> snapshot.statusDetail
            snapshot.state == AssistantState.LISTENING -> "Listening…"
            else -> "Ready for \"Hey Itachi\""
        }

        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_itachi)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPending)
            .addAction(
                0,
                context.getString(R.string.notification_action_start),
                startPending
            )
            .addAction(
                0,
                context.getString(R.string.notification_action_pause),
                pausePending
            )
            .addAction(
                0,
                context.getString(R.string.notification_action_stop),
                stopPending
            )
            .build()
    }

    fun updateServiceNotification(snapshot: AssistantRuntimeSnapshot) {
        if (!permissionManager.hasNotifications()) return
        systemManager.notify(SERVICE_NOTIFICATION_ID, buildServiceNotification(snapshot))
    }

    fun showBootResumeNotification() {
        if (!permissionManager.hasNotifications()) return
        val resumeIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_RESUME_SERVICE_AFTER_BOOT, true)
        }
        val resumePending = PendingIntent.getActivity(
            context,
            REQ_BOOT_RESUME,
            resumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_RECOVERY)
            .setSmallIcon(R.drawable.ic_stat_itachi)
            .setContentTitle(context.getString(R.string.boot_resume_title))
            .setContentText(context.getString(R.string.boot_resume_text))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.boot_resume_text))
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(resumePending)
            .addAction(
                0,
                context.getString(R.string.notification_action_start),
                resumePending
            )
            .build()

        systemManager.notify(BOOT_NOTIFICATION_ID, notification)
    }

    fun cancelBootResumeNotification() {
        systemManager.cancel(BOOT_NOTIFICATION_ID)
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_SERVICE = "itachi_service_channel"
        const val CHANNEL_RECOVERY = "itachi_recovery_channel"
        const val SERVICE_NOTIFICATION_ID = 1001
        const val BOOT_NOTIFICATION_ID = 1002

        private const val REQ_OPEN = 10
        private const val REQ_START = 11
        private const val REQ_PAUSE = 12
        private const val REQ_STOP = 13
        private const val REQ_BOOT_RESUME = 14
    }
}
