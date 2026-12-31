package com.itachi.assistant.features.background

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class BatteryStatusInfo(
    val levelPercent: Int,
    val isCharging: Boolean,
    val isPowerSaveMode: Boolean,
    val isIgnoringBatteryOptimizations: Boolean
)

@Singleton
class ItachiBatteryManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val powerManager: PowerManager? =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    fun readStatus(): BatteryStatusInfo {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val powerSave = powerManager?.isPowerSaveMode ?: false
        val ignoringOptimizations = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        return BatteryStatusInfo(
            levelPercent = pct,
            isCharging = isCharging,
            isPowerSaveMode = powerSave,
            isIgnoringBatteryOptimizations = ignoringOptimizations
        )
    }

    /**
     * Optional user-initiated intent requesting battery optimization exemption.
     * Call ONLY after displaying a clear explanation and receiving explicit user confirmation.
     */
    @SuppressLint("BatteryLife")
    fun createRequestIgnoreOptimizationsIntent(): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun createBatteryOptimizationListIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }
}
