package com.itachi.assistant.features.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itachi.assistant.core.permissions.ItachiPermissionType
import com.itachi.assistant.core.permissions.PermissionGrantStatus
import com.itachi.assistant.core.permissions.PermissionItemState
import com.itachi.assistant.features.voice.ItachiViewModel
import com.itachi.assistant.ui.theme.ItachiColors

@Composable
fun PermissionScreen(
    viewModel: ItachiViewModel,
    onBack: () -> Unit
) {
    val items by viewModel.permissions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshSystemStatus()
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
            Text("Permission Manager", style = MaterialTheme.typography.titleLarge)
        }

        Text(
            text = "ITACHI AI requests permissions individually only when needed. " +
                "Future Phase 4/6 permissions are shown for transparency and are not required yet.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        items.forEach { item ->
            PermissionCard(
                item = item,
                onAction = {
                    val runtime = item.runtimePermissionName
                    val alreadyRequested = when (item.type) {
                        ItachiPermissionType.RECORD_AUDIO -> settings.micPermissionRequestedBefore
                        ItachiPermissionType.POST_NOTIFICATIONS -> settings.notifPermissionRequestedBefore
                        else -> false
                    }

                    if (runtime != null && !alreadyRequested && item.status == PermissionGrantStatus.DENIED) {
                        when (item.type) {
                            ItachiPermissionType.RECORD_AUDIO -> viewModel.markMicRequested()
                            ItachiPermissionType.POST_NOTIFICATIONS -> viewModel.markNotifRequested()
                            else -> Unit
                        }
                        runtimeLauncher.launch(runtime)
                    } else {
                        viewModel.openPermissionSettings(item.type)
                    }
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun PermissionCard(
    item: PermissionItemState,
    onAction: () -> Unit
) {
    val (badgeText, badgeColor) = when (item.status) {
        PermissionGrantStatus.GRANTED -> "GRANTED" to ItachiColors.ActiveEmerald
        PermissionGrantStatus.DENIED -> "REQUIRED / OFF" to ItachiColors.WarningAmber
        PermissionGrantStatus.NOT_REQUIRED_ON_OS -> "N/A ON OS" to ItachiColors.InfoBlue
        PermissionGrantStatus.FUTURE_OPTIONAL -> "FUTURE PHASE" to ItachiColors.TextMuted
    }

    Surface(
        color = ItachiColors.CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ItachiColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.type.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = badgeColor,
                            fontSize = 9.sp
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(text = item.type.description, style = MaterialTheme.typography.bodySmall)

            if (item.status == PermissionGrantStatus.DENIED) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Recovery: ${item.type.recoveryHint}",
                    style = MaterialTheme.typography.bodySmall.copy(color = ItachiColors.WarningAmber)
                )
            }

            if (!item.type.isInstallTime &&
                item.status != PermissionGrantStatus.NOT_REQUIRED_ON_OS &&
                !item.type.isFutureOnly
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onAction,
                    border = BorderStroke(1.dp, badgeColor),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = badgeColor)
                ) {
                    Text(
                        if (item.status == PermissionGrantStatus.GRANTED) "Open Settings" else "Allow / Settings",
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
