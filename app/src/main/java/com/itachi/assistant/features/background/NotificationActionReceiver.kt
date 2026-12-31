package com.itachi.assistant.features.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.itachi.assistant.core.common.AssistantStateHolder
import com.itachi.assistant.features.voice.ConversationManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Handles Start / Pause / Stop notification button actions reliably even when
 * the Activity UI is in the background.
 */
@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {

    @Inject lateinit var stateHolder: AssistantStateHolder
    @Inject lateinit var conversationManager: ConversationManager

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            ItachiForegroundService.ACTION_PAUSE -> {
                conversationManager.pauseAllListening(isPrivacyPause = false)
            }
            ItachiForegroundService.ACTION_RESUME -> {
                if (stateHolder.snapshot.value.isServiceRunning) {
                    conversationManager.resumeFromPause()
                } else {
                    ItachiForegroundService.sendAction(context, ItachiForegroundService.ACTION_START)
                }
            }
            ItachiForegroundService.ACTION_STOP -> {
                ItachiForegroundService.sendAction(context, ItachiForegroundService.ACTION_STOP)
            }
        }
    }
}
