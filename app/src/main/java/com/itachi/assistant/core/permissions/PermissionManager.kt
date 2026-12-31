package com.itachi.assistant.core.permissions

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class ItachiPermissionType(
    val title: String,
    val description: String,
    val recoveryHint: String,
    val isFutureOnly: Boolean = false,
    val isInstallTime: Boolean = false
) {
    RECORD_AUDIO(
        title = "Microphone",
        description = "Required for offline wake-word detection (\"Hey Itachi\") and voice command recognition.",
        recoveryHint = "Open App Settings → Permissions → Microphone → Allow only while using the app."
    ),
    POST_NOTIFICATIONS(
        title = "Notifications",
        description = "Required on Android 13+ to show persistent listening controls (Start/Pause/Stop) and reboot resume alerts.",
        recoveryHint = "Open App Settings → Notifications → Allow notifications."
    ),
    SYSTEM_ALERT_WINDOW(
        title = "Display Over Other Apps",
        description = "Optional permission used only for the movable Sharingan floating assistant bubble.",
        recoveryHint = "Enable \"Allow display over other apps\" for ITACHI AI in Android Settings."
    ),
    RECEIVE_BOOT_COMPLETED(
        title = "Run At Startup",
        description = "Allows ITACHI to restore preferences after reboot and post a resume notification (Android 14+ restricts auto mic start).",
        recoveryHint = "Install-time permission; check Battery/Auto-start rules in device settings if OEM blocks receivers.",
        isInstallTime = true
    ),
    FOREGROUND_SERVICE(
        title = "Foreground Service",
        description = "Allows background voice controls with a visible persistent notification.",
        recoveryHint = "Granted automatically by Android.",
        isInstallTime = true
    ),
    FOREGROUND_SERVICE_MICROPHONE(
        title = "Microphone Foreground Service",
        description = "Required on Android 14+ to keep microphone listening active while a visible notification is shown.",
        recoveryHint = "Granted automatically alongside Microphone permission when started from foreground.",
        isInstallTime = true
    ),
    ACCESSIBILITY_SERVICE(
        title = "Accessibility Service (Phase 4)",
        description = "Reserved for future opt-in phone automation in Phase 4. Not requested or used in Phase 1/2.",
        recoveryHint = "Not needed yet. Will be requested only when you enable Phase 4 automation.",
        isFutureOnly = true
    ),
    USAGE_ACCESS(
        title = "Usage Access (Phase 4/6)",
        description = "Reserved for future context-aware smart features. Not requested or used in Phase 1/2.",
        recoveryHint = "Not needed yet. Will be requested only when you enable Phase 4/6 features.",
        isFutureOnly = true
    )
}

enum class PermissionGrantStatus {
    GRANTED,
    DENIED,
    NOT_REQUIRED_ON_OS,
    FUTURE_OPTIONAL
}

data class PermissionItemState(
    val type: ItachiPermissionType,
    val status: PermissionGrantStatus,
    val runtimePermissionName: String? = null
)

@Singleton
class PermissionManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _items = MutableStateFlow<List<PermissionItemState>>(emptyList())
    val items: StateFlow<List<PermissionItemState>> = _items.asStateFlow()

    init {
        refresh()
    }

    fun hasRecordAudio(): Boolean = isRuntimeGranted(Manifest.permission.RECORD_AUDIO)

    fun hasNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isRuntimeGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun hasOverlay(): Boolean = Settings.canDrawOverlays(context)

    fun hasUsageAccess(): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun hasAccessibilityEnabled(): Boolean {
        return try {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabled.contains(context.packageName, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun refresh() {
        _items.value = listOf(
            PermissionItemState(
                type = ItachiPermissionType.RECORD_AUDIO,
                status = if (hasRecordAudio()) PermissionGrantStatus.GRANTED else PermissionGrantStatus.DENIED,
                runtimePermissionName = Manifest.permission.RECORD_AUDIO
            ),
            PermissionItemState(
                type = ItachiPermissionType.POST_NOTIFICATIONS,
                status = when {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ->
                        PermissionGrantStatus.NOT_REQUIRED_ON_OS
                    hasNotifications() -> PermissionGrantStatus.GRANTED
                    else -> PermissionGrantStatus.DENIED
                },
                runtimePermissionName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.POST_NOTIFICATIONS
                } else {
                    null
                }
            ),
            PermissionItemState(
                type = ItachiPermissionType.SYSTEM_ALERT_WINDOW,
                status = if (hasOverlay()) PermissionGrantStatus.GRANTED else PermissionGrantStatus.DENIED
            ),
            PermissionItemState(
                type = ItachiPermissionType.RECEIVE_BOOT_COMPLETED,
                status = if (isRuntimeGranted(Manifest.permission.RECEIVE_BOOT_COMPLETED)) {
                    PermissionGrantStatus.GRANTED
                } else {
                    PermissionGrantStatus.DENIED
                }
            ),
            PermissionItemState(
                type = ItachiPermissionType.FOREGROUND_SERVICE,
                status = if (isRuntimeGranted(Manifest.permission.FOREGROUND_SERVICE)) {
                    PermissionGrantStatus.GRANTED
                } else {
                    PermissionGrantStatus.DENIED
                }
            ),
            PermissionItemState(
                type = ItachiPermissionType.FOREGROUND_SERVICE_MICROPHONE,
                status = when {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                        PermissionGrantStatus.NOT_REQUIRED_ON_OS
                    isRuntimeGranted(Manifest.permission.FOREGROUND_SERVICE_MICROPHONE) && hasRecordAudio() ->
                        PermissionGrantStatus.GRANTED
                    else -> PermissionGrantStatus.DENIED
                }
            ),
            PermissionItemState(
                type = ItachiPermissionType.ACCESSIBILITY_SERVICE,
                status = if (hasAccessibilityEnabled()) {
                    PermissionGrantStatus.GRANTED
                } else {
                    PermissionGrantStatus.FUTURE_OPTIONAL
                }
            ),
            PermissionItemState(
                type = ItachiPermissionType.USAGE_ACCESS,
                status = if (hasUsageAccess()) {
                    PermissionGrantStatus.GRANTED
                } else {
                    PermissionGrantStatus.FUTURE_OPTIONAL
                }
            )
        )
    }

    fun openAppDetailsSettings(): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openOverlaySettings(): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openNotificationSettings(): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openAccessibilitySettings(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openUsageAccessSettings(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun settingsIntentFor(type: ItachiPermissionType): Intent = when (type) {
        ItachiPermissionType.SYSTEM_ALERT_WINDOW -> openOverlaySettings()
        ItachiPermissionType.POST_NOTIFICATIONS -> openNotificationSettings()
        ItachiPermissionType.ACCESSIBILITY_SERVICE -> openAccessibilitySettings()
        ItachiPermissionType.USAGE_ACCESS -> openUsageAccessSettings()
        else -> openAppDetailsSettings()
    }

    private fun isRuntimeGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
