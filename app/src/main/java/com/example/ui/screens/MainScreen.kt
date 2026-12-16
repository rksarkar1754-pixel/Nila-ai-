package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AssistantConfig
import com.example.data.AssistantStatus
import com.example.data.PendingActionConfirmation
import com.example.data.PermissionType
import com.example.data.RawLogEntry
import com.example.data.TranscriptAuthor
import com.example.data.TranscriptEntry
import com.example.data.VoiceLanguage
import com.example.ui.components.FuturisticOrbVisualizer
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralStop
import com.example.ui.theme.CoralStopDark
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.NavyCardBorder
import com.example.ui.theme.NavyPillBg
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MainAssistantScreen(
    config: AssistantConfig,
    status: AssistantStatus,
    livePartialSpeech: String,
    audioLevel: Float,
    isMicMuted: Boolean,
    transcript: List<TranscriptEntry>,
    rawLogs: List<RawLogEntry>,
    pendingConfirmation: PendingActionConfirmation?,
    onOpenSettings: () -> Unit,
    onToggleMainAction: () -> Unit,
    onToggleMicMute: () -> Unit,
    onClearTranscript: () -> Unit,
    onSubmitTextCommand: (String) -> Unit,
    onConfirmPendingAction: () -> Unit,
    onDismissPendingAction: () -> Unit,
    onOpenPermissionSetup: (PermissionType) -> Unit
) {
    var showKeyboardInput by rememberSaveable { mutableStateOf(false) }
    var showLogView by rememberSaveable { mutableStateOf(false) }
    var typedCommand by rememberSaveable { mutableStateOf("") }

    val listState = rememberLazyListState()
    LaunchedEffect(transcript.size, livePartialSpeech, showLogView, rawLogs.size) {
        val targetCount = if (showLogView) rawLogs.size else transcript.size
        if (targetCount > 0) {
            listState.animateScrollToItem((targetCount - 1).coerceAtLeast(0))
        }
    }

    val spacedTitle = remember(config.assistantName) {
        config.assistantName.trim().ifBlank { "Nila" }
            .uppercase()
            .toCharArray()
            .joinToString(" . ")
    }

    val statusText = when (config.voiceLanguage) {
        VoiceLanguage.BENGALI -> status.labelBn
        VoiceLanguage.AUTO -> "${status.labelBn} • ${status.labelEn}"
        VoiceLanguage.ENGLISH -> status.labelEn
    }

    val isSessionActive = status == AssistantStatus.LISTENING ||
        status == AssistantStatus.WAKE_STANDBY ||
        status == AssistantStatus.PROCESSING ||
        status == AssistantStatus.SPEAKING

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MidnightVoid, DeepNavyBg, Color(0xFF040A15))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spacedTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when (status) {
                                        AssistantStatus.LISTENING, AssistantStatus.WAKE_STANDBY -> CyanGlow
                                        AssistantStatus.SPEAKING -> EmeraldActive
                                        AssistantStatus.PROCESSING -> AmberWarn
                                        AssistantStatus.ERROR -> CoralStop
                                        AssistantStatus.IDLE -> TextMuted
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NavyPillBg.copy(alpha = 0.9f))
                        .border(1.dp, NavyCardBorder, CircleShape)
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Open Settings",
                        tint = CyanGlow,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Central Orb Radar Visualizer
            FuturisticOrbVisualizer(
                assistantName = config.assistantName,
                status = status,
                audioLevel = audioLevel,
                onOrbClick = onToggleMainAction,
                modifier = Modifier
                    .size(224.dp)
                    .testTag("orb_visualizer")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = when (status) {
                    AssistantStatus.LISTENING -> "Listening... speak now"
                    AssistantStatus.WAKE_STANDBY -> "Say \"Hey ${config.assistantName}\"..."
                    AssistantStatus.PROCESSING -> "Processing with Gemini..."
                    AssistantStatus.SPEAKING -> "${config.assistantName} is speaking..."
                    AssistantStatus.ERROR -> "Check connection or permissions"
                    AssistantStatus.IDLE -> "Tap orb or Start to speak"
                },
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Pending Action Confirmation Card (calls / smart reply confirm)
            AnimatedVisibility(visible = pendingConfirmation != null) {
                pendingConfirmation?.let { pending ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .border(1.dp, CyanGlow.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                        color = NavySurfaceElevated,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = pending.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = CyanBright
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = pending.previewText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    onClick = onDismissPendingAction,
                                    modifier = Modifier.testTag("cancel_pending_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("বাতিল")
                                }
                                Spacer(Modifier.width(10.dp))
                                Button(
                                    onClick = onConfirmPendingAction,
                                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = MidnightVoid),
                                    modifier = Modifier.testTag("confirm_pending_button")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("পাঠাও / কল")
                                }
                            }
                        }
                    }
                }
            }

            // Live Transcript / Log Box
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, NavyCardBorder, RoundedCornerShape(24.dp)),
                color = NavySurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Card Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showLogView) "RAW CONNECTION LOG" else "TRANSCRIPT",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { showKeyboardInput = !showKeyboardInput },
                                modifier = Modifier.testTag("toggle_text_input_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Keyboard,
                                    contentDescription = "Type command",
                                    tint = if (showKeyboardInput) CyanGlow else TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (showLogView) NavyPillBg else Color.Transparent)
                                    .clickable { showLogView = !showLogView }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("toggle_log_view_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = "Toggle connection log",
                                    tint = if (showLogView) CyanGlow else TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "LOG",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (showLogView) CyanGlow else TextMuted
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Row(
                                modifier = Modifier.padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isSessionActive) CyanGlow else EmeraldActive)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanBright
                                )
                            }
                        }
                    }

                    // Live User Speech Indicator ("YOU • LIVE")
                    if (!showLogView && (livePartialSpeech.isNotBlank() || status == AssistantStatus.LISTENING)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "YOU • LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanGlow
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(NavyPillBg)
                                    .border(1.dp, CyanGlow.copy(alpha = 0.7f), RoundedCornerShape(50))
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = if (livePartialSpeech.isNotBlank()) "$livePartialSpeech |" else "you |",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                    }

                    // Transcript or Raw Logs Feed
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showLogView) {
                            if (rawLogs.isEmpty()) {
                                item {
                                    Text(
                                        text = "No connection events logged yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            } else {
                                items(rawLogs, key = { it.id }) { logItem ->
                                    Text(
                                        text = "[${logItem.tag}] ${logItem.message}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (logItem.isError) CoralStop else TextSecondary
                                    )
                                }
                            }
                        } else {
                            items(transcript, key = { it.id }) { item ->
                                TranscriptBubble(
                                    entry = item,
                                    onOpenPermissionSetup = onOpenPermissionSetup
                                )
                            }
                        }
                    }

                    // Optional Keyboard Command Input Bar
                    AnimatedVisibility(visible = showKeyboardInput) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = typedCommand,
                                onValueChange = { typedCommand = it },
                                placeholder = {
                                    Text(
                                        text = "বাংলা বা ইংরেজিতে লিখুন...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = {
                                    if (typedCommand.isNotBlank()) {
                                        onSubmitTextCommand(typedCommand)
                                        typedCommand = ""
                                    }
                                }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyanGlow,
                                    unfocusedBorderColor = NavyCardBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("command_text_input")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    if (typedCommand.isNotBlank()) {
                                        onSubmitTextCommand(typedCommand)
                                        typedCommand = ""
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(CyanGlow)
                                    .testTag("send_text_command_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send command",
                                    tint = MidnightVoid
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Bottom Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Microphone Toggle
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onToggleMicMute,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(if (isMicMuted) CoralStop.copy(alpha = 0.2f) else NavyPillBg)
                            .border(
                                1.dp,
                                if (isMicMuted) CoralStop else NavyCardBorder,
                                CircleShape
                            )
                            .testTag("mic_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (isMicMuted) "Unmute microphone" else "Mute microphone",
                            tint = if (isMicMuted) CoralStop else TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isMicMuted) "MUTED" else "MIC",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                // Prominent Red Stop / Action Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(14.dp, CircleShape, ambientColor = CoralStop, spotColor = CoralStop)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isSessionActive) {
                                        listOf(CoralStop, CoralStopDark)
                                    } else {
                                        listOf(CyanGlow, ElectricBlue)
                                    }
                                )
                            )
                            .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .clickable(onClick = onToggleMainAction)
                            .testTag("main_stop_action_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSessionActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = if (isSessionActive) "Stop assistant" else "Start listening",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isSessionActive) "STOP" else "START",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Clear / Trash Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onClearTranscript,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(NavyPillBg)
                            .border(1.dp, NavyCardBorder, CircleShape)
                            .testTag("clear_transcript_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear transcript",
                            tint = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "CLEAR",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun TranscriptBubble(
    entry: TranscriptEntry,
    onOpenPermissionSetup: (PermissionType) -> Unit
) {
    when (entry.author) {
        TranscriptAuthor.USER -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .clip(RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp))
                        .background(NavyPillBg)
                        .border(1.dp, CyanGlow.copy(alpha = 0.45f), RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        }
        TranscriptAuthor.ASSISTANT -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .clip(RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp))
                        .background(NavySurfaceElevated)
                        .border(1.dp, NavyCardBorder, RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        }
        TranscriptAuthor.ACTION -> {
            val accent = if (entry.isActionSuccess == false) AmberWarn else EmeraldActive
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                color = accent.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (entry.isActionSuccess == false) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = entry.actionBadge ?: "ACTION",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    entry.permissionActionTarget?.let { permType ->
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = { onOpenPermissionSetup(permType) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Open Permission Settings →",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanGlow
                            )
                        }
                    }
                }
            }
        }
        TranscriptAuthor.SYSTEM_LOG -> {
            Text(
                text = entry.text,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
