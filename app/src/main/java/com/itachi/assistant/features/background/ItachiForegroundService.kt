package com.itachi.assistant.features.background

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.itachi.assistant.core.common.AssistantState
import com.itachi.assistant.core.common.AssistantStateHolder
import com.itachi.assistant.core.permissions.PermissionManager
import com.itachi.assistant.data.preferences.ItachiPreferences
import com.itachi.assistant.features.voice.ConversationManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android 10–15 compliant foreground microphone service.
 * Reuses the singleton ConversationManager, WakeWordManager, and AssistantStateHolder
 * so there are NEVER duplicate microphone engines or speech recognizers.
 */
@AndroidEntryPoint
class ItachiForegroundService : Service() {

    @Inject lateinit var stateHolder: AssistantStateHolder
    @Inject lateinit var notificationManager: ItachiNotificationManager
    @Inject lateinit var conversationManager: ConversationManager
    @Inject lateinit var overlayManager: OverlayManager
    @Inject lateinit var permissionManager: PermissionManager
    @Inject lateinit var preferences: ItachiPreferences

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationSyncJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager.ensureChannels()
        stateHolder.setServiceRunning(true)

        notificationSyncJob = serviceScope.launch {
            stateHolder.snapshot.collectLatest { snap ->
                if (snap.isServiceRunning) {
                    notificationManager.updateServiceNotification(snap)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        if (action == ACTION_STOP) {
            handleStop()
            return START_NOT_STICKY
        }

        if (!promoteToForeground()) {
            stateHolder.setServiceRunning(false)
            stateHolder.setState(
                AssistantState.ERROR,
                "Android blocked background microphone start. Open ITACHI AI to start listening."
            )
            notificationManager.showBootResumeNotification()
            stopSelf()
            return START_NOT_STICKY
        }

        notificationManager.cancelBootResumeNotification()
        stateHolder.setServiceRunning(true)

        when (action) {
            ACTION_START, ACTION_RESUME -> {
                serviceScope.launch {
                    preferences.setBackgroundServiceDesired(true)
                    val settings = preferences.current()
                    if (settings.overlayBubbleEnabled && permissionManager.hasOverlay()) {
                        overlayManager.show()
                    }
                    conversationManager.resumeFromPause()
                }
            }
            ACTION_PAUSE -> {
                conversationManager.pauseAllListening(isPrivacyPause = false)
            }
            ACTION_SHOW_OVERLAY -> {
                overlayManager.show()
            }
            ACTION_HIDE_OVERLAY -> {
                overlayManager.hide()
            }
        }

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Keep persistent notification and compliant state intact when user swipes away recents.
        if (stateHolder.snapshot.value.isServiceRunning) {
            notificationManager.updateServiceNotification(stateHolder.snapshot.value)
        }
    }

    override fun onDestroy() {
        notificationSyncJob?.cancel()
        stateHolder.setServiceRunning(false)
        overlayManager.hide()
        conversationManager.stopAllAudio()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(): Boolean {
        if (!permissionManager.hasRecordAudio()) {
            Log.w(TAG, "Cannot start microphone foreground service without RECORD_AUDIO")
            return false
        }
        val notification = notificationManager.buildServiceNotification(stateHolder.snapshot.value)
        return try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                ItachiNotificationManager.SERVICE_NOTIFICATION_ID,
                notification,
                fgsType
            )
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException starting microphone FGS", e)
            false
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                Log.e(TAG, "ForegroundServiceStartNotAllowedException on API 31+", e)
                false
            } else {
                Log.e(TAG, "Failed to enter foreground", e)
                false
            }
        }
    }

    private fun handleStop() {
        serviceScope.launch { preferences.setBackgroundServiceDesired(false) }
        overlayManager.hide()
        conversationManager.stopAllAudio()
        stateHolder.setServiceRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "ItachiFGS"

        const val ACTION_START = "com.itachi.assistant.action.START"
        const val ACTION_RESUME = "com.itachi.assistant.action.RESUME"
        const val ACTION_PAUSE = "com.itachi.assistant.action.PAUSE"
        const val ACTION_STOP = "com.itachi.assistant.action.STOP"
        const val ACTION_SHOW_OVERLAY = "com.itachi.assistant.action.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.itachi.assistant.action.HIDE_OVERLAY"

        fun sendAction(context: Context, action: String): Boolean {
            val intent = Intent(context, ItachiForegroundService::class.java).apply {
                this.action = action
            }
            return try {
                if (action == ACTION_STOP) {
                    context.startService(intent)
                } else {
                    ContextCompat.startForegroundService(context, intent)
                }
                true
            } catch (e: Exception) {
                Log.w(TAG, "Could not dispatch service action $action", e)
                false
            }
        }
    }
}
