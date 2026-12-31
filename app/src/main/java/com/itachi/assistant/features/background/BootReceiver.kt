package com.itachi.assistant.features.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.itachi.assistant.core.permissions.PermissionManager
import com.itachi.assistant.data.preferences.ItachiPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Restores eligible background state after device reboot or app update.
 *
 * IMPORTANT (Android 12–15 compliance):
 * Android prohibits starting a `microphone` Foreground Service directly from BOOT_COMPLETED
 * on modern versions. When restricted or disallowed, this receiver posts a notification
 * inviting the user to tap once to resume listening.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var preferences: ItachiPreferences
    @Inject lateinit var permissionManager: PermissionManager
    @Inject lateinit var notificationManager: ItachiNotificationManager

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = preferences.current()
                if (!settings.autoStartOnBootEnabled || !settings.backgroundServiceDesired || settings.privacyPaused) {
                    return@launch
                }
                if (!permissionManager.hasRecordAudio()) {
                    return@launch
                }

                // Android 12+ (API 31+) restricts background FGS mic starts; show compliant resume prompt.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Log.i(TAG, "API ${Build.VERSION.SDK_INT}: showing compliant boot resume notification.")
                    notificationManager.showBootResumeNotification()
                } else {
                    val started = ItachiForegroundService.sendAction(context, ItachiForegroundService.ACTION_START)
                    if (!started) {
                        notificationManager.showBootResumeNotification()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Boot recovery encountered an error", e)
                notificationManager.showBootResumeNotification()
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
