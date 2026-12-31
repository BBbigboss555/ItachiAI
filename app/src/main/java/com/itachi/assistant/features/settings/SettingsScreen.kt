package com.itachi.assistant.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itachi.assistant.core.common.AssistantLanguage
import com.itachi.assistant.core.common.PowerMode
import com.itachi.assistant.features.voice.ItachiViewModel
import com.itachi.assistant.ui.theme.ItachiColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: ItachiViewModel,
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val battery by viewModel.batteryStatus.collectAsStateWithLifecycle()
    val runtime by viewModel.runtimeState.collectAsStateWithLifecycle()

    var showBatteryRationaleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshSystemStatus()
    }

    if (showBatteryRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showBatteryRationaleDialog = false },
            containerColor = ItachiColors.CardSurface,
            title = { Text("Allow Unrestricted Battery?", color = ItachiColors.TextPrimary) },
            text = {
                Text(
                    "Android may pause background wake-word listening during Doze mode. " +
                        "Granting an exemption helps keep \"Hey Itachi\" responsive, but may increase battery use. " +
                        "This is completely optional.",
                    color = ItachiColors.TextMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBatteryRationaleDialog = false
                        viewModel.openBatteryOptimizationRequest()
                    }
                ) {
                    Text("Open Setting", color = ItachiColors.Ember)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryRationaleDialog = false }) {
                    Text("Not Now", color = ItachiColors.TextMuted)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ItachiColors.Obsidian)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = ItachiColors.TextPrimary
                )
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Language Section
        SettingsCard(title = "LANGUAGE & RECOGNITION") {
            Text("Active Language Mode", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistantLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { viewModel.setLanguage(lang) },
                        label = { Text(lang.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ItachiColors.Crimson.copy(alpha = 0.25f),
                            selectedLabelColor = ItachiColors.TextPrimary,
                            labelColor = ItachiColors.TextMuted
                        )
                    )
                }
            }
            ToggleRow(
                title = "Prefer Offline Speech Recognition",
                subtitle = "Uses downloaded on-device language packs when available.",
                checked = settings.offlineSpeechPreferred,
                onCheckedChange = viewModel::setOfflineSpeechPreferred
            )
            ToggleRow(
                title = "Continuous Conversation",
                subtitle = "Keep listening for follow-ups without repeating \"Hey Itachi\".",
                checked = settings.continuousConversationEnabled,
                onCheckedChange = viewModel::setContinuousConversation
            )
            Text(
                text = "Inactivity Timeout: ${settings.inactivityTimeoutSeconds}s",
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = settings.inactivityTimeoutSeconds.toFloat(),
                onValueChange = { viewModel.setInactivityTimeoutSeconds(it.toInt()) },
                valueRange = 5f..45f,
                colors = SliderDefaults.colors(
                    thumbColor = ItachiColors.Ember,
                    activeTrackColor = ItachiColors.Crimson
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Wake Word Section
        SettingsCard(title = "OFFLINE WAKE WORD (\"HEY ITACHI\")") {
            Text(
                text = "Engine: ${runtime.wakeWordEngineType.displayName}",
                style = MaterialTheme.typography.bodySmall.copy(color = ItachiColors.InfoBlue)
            )
            ToggleRow(
                title = "Enable Wake Word",
                subtitle = "Runs locally on-device with zero continuous cloud audio streaming.",
                checked = settings.wakeWordEnabled,
                onCheckedChange = viewModel::setWakeWordEnabled
            )
            Text(
                text = "Sensitivity: ${String.format(Locale.US, "%.2f", settings.wakeWordSensitivity)}",
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = settings.wakeWordSensitivity,
                onValueChange = viewModel::setWakeWordSensitivity,
                valueRange = 0.1f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = ItachiColors.Ember,
                    activeTrackColor = ItachiColors.Crimson
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Voice / TTS Section
        SettingsCard(title = "VOICE & TEXT-TO-SPEECH") {
            ToggleRow(
                title = "Jarvis-Inspired Voice Profile",
                subtitle = "Calm, slightly deeper pacing using installed system voices.",
                checked = settings.jarvisVoiceProfile,
                onCheckedChange = viewModel::setJarvisVoiceProfile
            )
            Text(
                text = "Pitch: ${String.format(Locale.US, "%.2f", settings.ttsPitch)}",
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = settings.ttsPitch,
                onValueChange = viewModel::setTtsPitch,
                valueRange = 0.6f..1.4f,
                colors = SliderDefaults.colors(
                    thumbColor = ItachiColors.Ember,
                    activeTrackColor = ItachiColors.Crimson
                )
            )
            Text(
                text = "Speed: ${String.format(Locale.US, "%.2f", settings.ttsSpeechRate)}",
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = settings.ttsSpeechRate,
                onValueChange = viewModel::setTtsSpeechRate,
                valueRange = 0.6f..1.5f,
                colors = SliderDefaults.colors(
                    thumbColor = ItachiColors.Ember,
                    activeTrackColor = ItachiColors.Crimson
                )
            )

            OutlinedButton(
                onClick = viewModel::previewVoice,
                border = BorderStroke(1.dp, ItachiColors.Crimson),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ItachiColors.TextPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Test Voice Profile")
            }

            if (voices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Installed EN/HI Voices (tap to select):", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(4.dp))
                voices.take(8).forEach { voice ->
                    val selected = settings.selectedVoiceName == voice.name
                    Surface(
                        color = if (selected) ItachiColors.Crimson.copy(alpha = 0.2f) else ItachiColors.VoidSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) ItachiColors.Crimson else ItachiColors.CardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { viewModel.setSelectedVoiceName(voice.name) }
                    ) {
                        Text(
                            text = "${voice.displayLabel} ${if (voice.isOffline) "(Offline)" else "(Network)"}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (selected) ItachiColors.TextPrimary else ItachiColors.TextMuted
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Background & Battery Section
        SettingsCard(title = "BACKGROUND & BATTERY OPTIMIZATION") {
            ToggleRow(
                title = "Resume Prompt After Reboot",
                subtitle = "On Android 12+, shows a tap-to-resume notification after reboot.",
                checked = settings.autoStartOnBootEnabled,
                onCheckedChange = viewModel::setAutoStartOnBoot
            )

            Text("Power Mode", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PowerMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.powerMode == mode,
                        onClick = { viewModel.setPowerMode(mode) },
                        label = { Text(mode.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ItachiColors.ActiveEmerald.copy(alpha = 0.2f),
                            selectedLabelColor = ItachiColors.ActiveEmerald,
                            labelColor = ItachiColors.TextMuted
                        )
                    )
                }
            }
            Text(
                text = settings.powerMode.description,
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = ItachiColors.VoidSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ItachiColors.CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Battery: ${if (battery.levelPercent >= 0) "${battery.levelPercent}%" else "Unknown"}" +
                            if (battery.isCharging) " (Charging)" else "",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Power Saver: ${if (battery.isPowerSaveMode) "ON" else "OFF"} • " +
                            "Optimization Exemption: ${if (battery.isIgnoringBatteryOptimizations) "GRANTED" else "STANDARD"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (!battery.isIgnoringBatteryOptimizations) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showBatteryRationaleDialog = true },
                    border = BorderStroke(1.dp, ItachiColors.WarningAmber),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ItachiColors.WarningAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.BatterySaver, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Request Battery Exemption (Optional)")
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = viewModel::openBatterySettingsList,
                    border = BorderStroke(1.dp, ItachiColors.CardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ItachiColors.TextMuted),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Manage Battery Settings")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Permissions & History Actions
        SettingsCard(title = "PRIVACY & PERMISSIONS") {
            OutlinedButton(
                onClick = onOpenPermissions,
                border = BorderStroke(1.dp, ItachiColors.Crimson),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ItachiColors.TextPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open Permission Manager")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = viewModel::clearHistory,
                border = BorderStroke(1.dp, ItachiColors.CardBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ItachiColors.WarningAmber),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Clear Local Conversation History")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = ItachiColors.CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ItachiColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(color = ItachiColors.Crimson)
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ItachiColors.Ember,
                checkedTrackColor = ItachiColors.Crimson.copy(alpha = 0.35f),
                uncheckedThumbColor = ItachiColors.TextMuted,
                uncheckedTrackColor = ItachiColors.VoidSurface
            )
        )
    }
}
