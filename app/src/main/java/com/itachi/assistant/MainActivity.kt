package com.itachi.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.itachi.assistant.core.permissions.PermissionManager
import com.itachi.assistant.features.background.ItachiForegroundService
import com.itachi.assistant.features.voice.ConversationManager
import com.itachi.assistant.navigation.AppNavigation
import com.itachi.assistant.ui.theme.ItachiColors
import com.itachi.assistant.ui.theme.ItachiTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var permissionManager: PermissionManager
    @Inject lateinit var conversationManager: ConversationManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchIntent(intent)

        setContent {
            ItachiTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding(),
                    color = ItachiColors.Obsidian
                ) {
                    AppNavigation()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        permissionManager.refresh()
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_RESUME_SERVICE_AFTER_BOOT, false)) {
            intent.removeExtra(EXTRA_RESUME_SERVICE_AFTER_BOOT)
            if (permissionManager.hasRecordAudio()) {
                ItachiForegroundService.sendAction(this, ItachiForegroundService.ACTION_START)
            }
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_VOICE_CONVERSATION, false)) {
            intent.removeExtra(EXTRA_OPEN_VOICE_CONVERSATION)
            if (permissionManager.hasRecordAudio()) {
                conversationManager.startUserTurn(fromWakeWord = false)
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_VOICE_CONVERSATION = "extra_open_voice_conversation"
        const val EXTRA_RESUME_SERVICE_AFTER_BOOT = "extra_resume_service_after_boot"
    }
}
