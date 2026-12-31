package com.itachi.assistant.features.voice

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itachi.assistant.core.common.AssistantState
import com.itachi.assistant.core.common.ConversationMessage
import com.itachi.assistant.core.permissions.ItachiPermissionType
import com.itachi.assistant.ui.animations.SharinganOrb
import com.itachi.assistant.ui.animations.VoiceWaveform
import com.itachi.assistant.ui.theme.ItachiColors

@Composable
fun VoiceScreen(
    viewModel: ItachiViewModel,
    onNavigateSettings: () -> Unit,
    onNavigatePermissions: () -> Unit
) {
    val runtime by viewModel.runtimeState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var typedInput by remember { mutableStateOf("") }

    // Request RECORD_AUDIO only when user explicitly taps mic / Start Service (never on launch).
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemStatus()
        if (granted) {
            viewModel.onMicButtonClicked()
        } else {
            onNavigatePermissions()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
        viewModel.startBackgroundService()
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF140508),
                        ItachiColors.Obsidian,
                        ItachiColors.Obsidian
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top bar: Logo + Status + Settings / Permissions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "ITACHI AI",
                        style = MaterialTheme.typography.displaySmall.copy(
                            color = ItachiColors.TextPrimary,
                            letterSpacing = 4.sp,
                            fontSize = 22.sp
                        )
                    )
                    Text(
                        text = "PHASE 1 + 2 • ${settings.language.badge}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = ItachiColors.Crimson,
                            fontSize = 10.sp
                        )
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigatePermissions) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = "Permissions",
                            tint = if (viewModel.hasMicPermission()) {
                                ItachiColors.TextMuted
                            } else {
                                ItachiColors.WarningAmber
                            }
                        )
                    }
                    IconButton(onClick = onNavigateSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = ItachiColors.TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live State + Background Service indicator pill row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(state = runtime.state)
                if (runtime.isServiceRunning) {
                    Surface(
                        color = ItachiColors.ActiveEmerald.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, ItachiColors.ActiveEmerald.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "BG ACTIVE",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = ItachiColors.ActiveEmerald,
                                fontSize = 10.sp
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Centerpiece Sharingan Orb + Waveform
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SharinganOrb(
                    state = runtime.state,
                    audioLevel = runtime.audioLevel,
                    size = 176.dp,
                    onClick = {
                        if (!viewModel.hasMicPermission()) {
                            viewModel.markMicRequested()
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.onMicButtonClicked()
                        }
                    }
                )

                Text(
                    text = runtime.statusDetail,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (runtime.state == AssistantState.ERROR) {
                            ItachiColors.WarningAmber
                        } else {
                            ItachiColors.TextMuted
                        }
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Text(
                    text = runtime.wakeWordEngineType.displayName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = ItachiColors.TextMuted.copy(alpha = 0.7f),
                        fontSize = 9.sp,
                        letterSpacing = 0.4.sp
                    ),
                    modifier = Modifier.padding(top = 2.dp)
                )

                Spacer(modifier = Modifier.height(6.dp))

                VoiceWaveform(
                    state = runtime.state,
                    audioLevel = runtime.audioLevel,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                AnimatedVisibility(visible = runtime.partialTranscript.isNotBlank()) {
                    Surface(
                        color = ItachiColors.CardSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ItachiColors.Crimson.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text(
                            text = "“${runtime.partialTranscript}”",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = ItachiColors.Ember
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Service + Privacy + Bubble Controls Card
            Surface(
                color = ItachiColors.CardSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ItachiColors.CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!runtime.isServiceRunning) {
                            OutlinedButton(
                                onClick = {
                                    if (!viewModel.hasMicPermission()) {
                                        viewModel.markMicRequested()
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !viewModel.hasNotificationPermission() &&
                                        !settings.notifPermissionRequestedBefore
                                    ) {
                                        viewModel.markNotifRequested()
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.startBackgroundService()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, ItachiColors.ActiveEmerald),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ItachiColors.ActiveEmerald
                                ),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Start BG", fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    if (runtime.state == AssistantState.PAUSED) {
                                        viewModel.resumeListening()
                                    } else {
                                        viewModel.pauseListening()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, ItachiColors.WarningAmber),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ItachiColors.WarningAmber
                                ),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Icon(
                                    if (runtime.state == AssistantState.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (runtime.state == AssistantState.PAUSED) "Resume" else "Pause",
                                    fontSize = 12.sp
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.stopBackgroundService() },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, ItachiColors.Crimson),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ItachiColors.Crimson
                                ),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val next = !runtime.isOverlayVisible
                                val ok = viewModel.toggleOverlayBubble(next)
                                if (!ok) {
                                    viewModel.openPermissionSettings(ItachiPermissionType.SYSTEM_ALERT_WINDOW)
                                }
                            },
                            border = BorderStroke(
                                1.dp,
                                if (runtime.isOverlayVisible) ItachiColors.Ember else ItachiColors.CardBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (runtime.isOverlayVisible) ItachiColors.Ember else ItachiColors.TextPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.BubbleChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bubble", fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Privacy kill switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (settings.privacyPaused) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (settings.privacyPaused) ItachiColors.WarningAmber else ItachiColors.TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Microphone Privacy Lock",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = ItachiColors.TextPrimary
                                )
                            )
                        }
                        Switch(
                            checked = settings.privacyPaused,
                            onCheckedChange = { viewModel.togglePrivacyPause(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ItachiColors.WarningAmber,
                                checkedTrackColor = ItachiColors.WarningAmber.copy(alpha = 0.28f),
                                uncheckedThumbColor = ItachiColors.TextMuted,
                                uncheckedTrackColor = ItachiColors.VoidSurface
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Conversation Feed
            Surface(
                color = ItachiColors.VoidSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ItachiColors.CardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Try saying:\n• \"Hey Itachi\"\n• \"Time kya hua hai?\"\n• \"आज बैटरी कितनी है?\"\n• \"Who are you?\"",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = ItachiColors.TextMuted
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            MessageBubble(msg)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom Input Row: Manual test text + Main Mic / Interrupt button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = typedInput,
                    onValueChange = { typedInput = it },
                    placeholder = {
                        Text("Type EN / HI / Hinglish…", fontSize = 13.sp, color = ItachiColors.TextMuted)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ItachiColors.Crimson,
                        unfocusedBorderColor = ItachiColors.CardBorder,
                        focusedContainerColor = ItachiColors.CardSurface,
                        unfocusedContainerColor = ItachiColors.CardSurface,
                        focusedTextColor = ItachiColors.TextPrimary,
                        unfocusedTextColor = ItachiColors.TextPrimary
                    ),
                    trailingIcon = {
                        if (typedInput.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    viewModel.sendTypedMessage(typedInput)
                                    typedInput = ""
                                }
                            ) {
                                Icon(Icons.Rounded.Send, contentDescription = "Send", tint = ItachiColors.Ember)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                FilledIconButton(
                    onClick = {
                        if (!viewModel.hasMicPermission()) {
                            viewModel.markMicRequested()
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.onMicButtonClicked()
                        }
                    },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = when (runtime.state) {
                            AssistantState.LISTENING -> ItachiColors.Ember
                            AssistantState.SPEAKING -> ItachiColors.WarningAmber
                            AssistantState.PAUSED -> ItachiColors.PausedSlate
                            else -> ItachiColors.Crimson
                        },
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = when {
                            runtime.isPrivacyPaused -> Icons.Rounded.MicOff
                            runtime.state == AssistantState.SPEAKING -> Icons.Rounded.VolumeOff
                            else -> Icons.Rounded.Mic
                        },
                        contentDescription = "Speak"
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(state: AssistantState) {
    val dotColor = when (state) {
        AssistantState.LISTENING -> ItachiColors.Ember
        AssistantState.PROCESSING -> Color(0xFFFF6B35)
        AssistantState.SPEAKING -> ItachiColors.Crimson
        AssistantState.BACKGROUND_ACTIVE -> ItachiColors.ActiveEmerald
        AssistantState.PAUSED -> ItachiColors.PausedSlate
        AssistantState.ERROR -> ItachiColors.WarningAmber
        AssistantState.IDLE -> ItachiColors.TextMuted
    }
    Surface(
        color = ItachiColors.CardSurface,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = state.displayLabel.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = ItachiColors.TextPrimary,
                    fontSize = 10.sp
                )
            )
        }
    }
}

@Composable
private fun MessageBubble(msg: ConversationMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (msg.isUser) {
                ItachiColors.Crimson.copy(alpha = 0.22f)
            } else {
                ItachiColors.CardSurface
            },
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (msg.isUser) 14.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 14.dp
            ),
            border = BorderStroke(
                1.dp,
                if (msg.isUser) ItachiColors.Crimson.copy(alpha = 0.45f) else ItachiColors.CardBorder
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = "${if (msg.isUser) "YOU" else "ITACHI"} • ${msg.language.badge}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (msg.isUser) ItachiColors.Ember else ItachiColors.TextMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
